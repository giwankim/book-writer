# Chapter 11. File Storage and Sync: Moving the Bytes Elsewhere

The upload has been running for almost eight minutes. It is a 1.2 GB video on a 20 Mbit/s mobile connection, the progress bar says 96%, and the train goes into a tunnel. When the signal returns, the progress bar says 0%.

Nothing exotic failed. The app sent one HTTP request with one enormous body, the connection died, and the server had nothing it could call a file. The bytes that did arrive passed through an application server on their way to a disk, so our side paid for them too, and threw them away.

The prompt is "design a file storage service that syncs across devices". Most candidates reach for object storage within a minute, and they are right to. That answers where the bytes go. It leaves open how they get there through tunnels, what happens when a laptop and a phone edit the same file, and how we ever delete anything without deleting a piece of somebody's document. All of that lives in a database far smaller than the files it describes.

## Requirements

A few questions settle the scope. How large can one file be? Do several devices edit the same file? Do we keep old versions? Is sharing between users part of this? Suppose the answers are 50 GB, yes, yes, and "leave sharing for later".

### Functional

- Upload a file from any device, and resume after a broken connection.
- Edit a file, which creates a new version.
- See changes made on another device and download them.
- Restore an older version while it is retained.

### Non-Functional

- **N1.** A broken upload repeats at most one 8 MiB block per parallel transfer.
- **N2.** File bytes never pass through our servers.
- **N3.** When two devices edit the same version, zero edits are silently overwritten.
- **N4.** Another online device learns of a change within 5 seconds.
- **N5.** 100% of committed versions can be downloaded.

Out of scope: sharing and permissions between accounts, live co-editing inside a document, full-text search.

N2 looks like a solution disguised as a requirement, and an interviewer may say so. The estimate is what earns it a place on the list.

## Estimation

| Assumption | Value |
|---|---|
| Daily users | 10 million |
| Files per user per day | 2 |
| Average file | 5 MB, or 1.2 blocks of 8 MiB |
| Metadata per version | 500 bytes |
| Peak factor | 5 |

That is 20 million files and 100 TB a day: 231 files/s on average and 1,160/s at peak. In bandwidth it is 9.26 Gbit/s on average and 46.3 Gbit/s at peak, in one direction, before anybody downloads anything. If application servers relayed the traffic, we would run a fleet whose only work is copying bytes between sockets, and every deploy would cut thousands of uploads. This is the number behind N2: clients talk to object storage directly.

Object storage takes it easily. The files become 24 million block uploads a day, 278/s on average and 1,390/s at peak, below the 3,500 writes/s from Chapter 2 for a single S3 prefix.

The metadata is small by comparison. Each file costs two API requests, one asking which blocks are missing and one committing the version, so 2,320 requests/s at peak. One Postgres primary carries that rate. Size is what ends the single database: 500 bytes per version is 10 GB a day, or 3.65 TB a year. We start with one primary and plan to shard by `account_id`, which every query in this design already has in hand.

## Entities and API

| Entity | Key columns |
|---|---|
| `accounts` | **account_id**, last_change_seq |
| `files` | **file_id**, account_id, path, current_version, deleted_at; unique (account_id, path) |
| `file_versions` | **file_id, version_no**, size_bytes, created_at |
| `file_version_blocks` | **file_id, version_no, block_no**, block_hash |
| `blocks` | **account_id, block_hash**, size_bytes, state, object_version, updated_at |
| `changes` | **account_id, change_seq**, file_id, version_no |

A version is an ordered list of block hashes. The file has no other physical form.

| Endpoint | Purpose | Responses |
|---|---|---|
| `POST /v1/block-uploads` | send hashes, learn which are missing | 200 with upload URLs, 409 `block_being_deleted` |
| `POST /v1/files` | commit version 1 at a path | 201, 409 `path_taken`, 409 `blocks_missing` |
| `POST /v1/files/{file_id}/versions` | commit on top of `base_version` | 201, 409 `version_conflict`, 409 `blocks_missing` |
| `GET /v1/files/{file_id}` | signed download URLs for the current or a named version | 200 |
| `GET /v1/changes?after_change_seq=&limit=` | what this device has not seen | 200 |

The two commit endpoints carry no `Idempotency-Key`. A repeated create collides with the unique path, and a repeated version collides with `base_version`. In both cases the server compares the request's block list with that of the version it would have created. If they match, the caller is repeating itself after a lost response, and it gets its original 201. A create whose path began with different content gets 409 `path_taken`.

## High-Level Design

```mermaid
flowchart LR
  A[Device A] -->|hashes, commit| API[Metadata API]
  API --> DB[(Metadata)]
  A -->|blocks| S{{Object storage}}
  API -->|check block| S
  API -.->|change hint| G[Gateway]
  G -.-> B[Device B]
  B -->|changes, file| API
  B -->|blocks| S
  C[Block collector] --> DB
  C --> S
```
Figure 1. Blocks travel on the lower path; every decision travels through the metadata API.

Follow one save. Device A splits the file into 8 MiB blocks and hashes each with SHA-256. It sends the hashes to `POST /v1/block-uploads` and receives a presigned URL for each block we do not have. A presigned URL is an ordinary object-storage URL with a signature and an expiry attached, so whoever holds it can perform that one operation without credentials of their own. The device uploads the blocks in parallel, then commits a version by sending the ordered hash list. Before it opens a transaction, the server checks storage for any listed block it has not yet confirmed.

After the commit, a hint goes to the account's other devices over the connections from Chapter 10. Device B asks for the changes after the last one it saw, fetches the file's block list, and downloads only the blocks it lacks.

The metric to watch comes from N5. A sampled audit takes recent versions, checks that every block they name exists in object storage, and pages somebody when the count of broken versions is above 0. There is no healthy percentage here, because each one is a file its owner believes is safe.

## Deep Dive: An Upload That Survives a Tunnel

This is N1 and N2. Go back to the train. The video is 144 blocks, and at 96% the device had finished 137 of them. With blocks as separate objects, the phone comes out of the tunnel and asks its first question again: which of these hashes are missing? The answer is 7. With four transfers in flight when the signal died, at most four blocks, about 34 MB, are sent twice.

The server needs no upload session for this. The state of an upload is the set of blocks that exist, and the resume call is the same as the first call. For each hash the server looks at the `blocks` row. A `stored` block is not missing. A `pending` one was promised earlier but never confirmed, so the server asks object storage whether the object is there. If so, it marks the row `stored`, provided the row has not changed meanwhile. S3 reads are strongly consistent after a write, so a block that finished uploading a moment ago is found.

Large files need care with expiry. Our URLs live for one hour. A 50 GB file is 5,961 blocks, and on that 20 Mbit/s uplink it takes more than five hours. If we signed everything at once, most of the URLs would be dead before the phone reached them. So the client asks in batches of 100 hashes, about 839 MB and under six minutes of uploading on this connection, and requests the next batch when it gets there. An expired URL costs one more question.

URLs also fail late. As one commenter on Hacker News [put it](https://news.ycombinator.com/item?id=19475702), with an invalid key "the URL will be signed but the error will only be raised when the client starts the upload." Signing is local arithmetic, and nobody checks the credential until the bytes arrive. AWS documents a second trap: "[In general, a presigned URL expires when the credential you used to create it is revoked, deleted, or deactivated](https://docs.aws.amazon.com/AmazonS3/latest/userguide/using-presigned-url.html)." A service that signs with credentials rotating in twenty minutes hands out one-hour URLs that live for twenty minutes. The client should treat a refused upload as a reason to ask for a new URL, once or twice, before showing an error.

Then there is the question of whether the bytes match their name. The object key is `{account_id}/{block_hash}`, but our servers never saw the bytes, so a buggy client could store garbage under a perfectly good hash. The signature therefore covers an `x-amz-checksum-sha256` header holding the hash, and S3 [fails the upload](https://docs.aws.amazon.com/AmazonS3/latest/userguide/checking-object-integrity-upload.html) with `BadDigest` if the body does not match. The upload also carries a signed `If-None-Match: *`, which [refuses to overwrite](https://docs.aws.amazon.com/AmazonS3/latest/userguide/conditional-writes.html) an existing object with a 412. The device treats a 412 as done. Whoever downloads the block hashes it again, because only the endpoint can tell that the whole path worked.

### Why not multipart upload?

S3 already has a resumable protocol. [Multipart upload](https://docs.aws.amazon.com/AmazonS3/latest/API/API_CreateMultipartUpload.html) starts an upload, takes numbered parts in any order, lists the parts it has, and joins them into one object. If the prompt were "accept large files once", I would use it and delete half of this section.

| | S3 multipart | Our blocks |
|---|---|---|
| Resume | ask for the parts of one upload ID | ask which hashes are missing |
| Changing 1 byte of 1 GB | upload again, or copy the unchanged ranges | upload one block |
| Size limit with 8 MiB pieces | 10,000 parts, 78 GiB | none from storage |
| Left behind by quitters | unfinished upload, billed until aborted | unreferenced blocks |

The second row decides it, because sync is mostly small edits to files we already hold. S3 can [copy ranges](https://docs.aws.amazon.com/AmazonS3/latest/API/API_UploadPartCopy.html) from an old object, but the client still needs block hashes to find them, and every version is stored whole. Dropbox described the same shape in [2014](https://dropbox.tech/infrastructure/streaming-file-synchronization), with 4 MB blocks identified by SHA-256 and a server that answers a commit with the blocks it still needs.

Fixed blocks have a limit worth volunteering. Overwrite a byte in the middle and one hash changes. Insert a byte at the front and every boundary moves by one, so every hash changes and the whole file goes up again. The known remedy is to cut blocks where the content says so, using a rolling hash. I would name it and wait to be asked, since most large media files are replaced whole or appended to.

## Deep Dive: Two Devices, One Version

This is N3 and N4. A laptop on a plane and a phone on the ground both hold version 3 of file 88. Both edit it. The phone commits and creates version 4. An hour later the laptop lands and commits.

If the server accepts whatever arrives last, the phone's work vanishes from the current version and nobody is told. Locking the file does not suit devices that spend hours offline. What we have is Chapter 5's problem with rare conflicts, so we use the same tool: a conditional update that states which version the writer started from.

```sql
WITH bumped AS (
  UPDATE files SET current_version = current_version + 1
  WHERE file_id = 88 AND account_id = 11 AND current_version = 3
  RETURNING file_id, account_id, current_version
), version AS (
  INSERT INTO file_versions (file_id, version_no, size_bytes)
  SELECT file_id, current_version, 5242880 FROM bumped
), seq AS (
  UPDATE accounts a SET last_change_seq = last_change_seq + 1
  FROM bumped b WHERE a.account_id = b.account_id
  RETURNING a.account_id, a.last_change_seq
)
INSERT INTO changes (account_id, change_seq, file_id, version_no)
SELECT b.account_id, s.last_change_seq, b.file_id, b.current_version
FROM bumped b JOIN seq s USING (account_id)
RETURNING change_seq, version_no;
```

On PostgreSQL 18, with the account's counter at 57, the first commit returns change 58 and version 4. A second commit with base 3, sent at the same time, waits for the first and then returns no row. The counter stays at 58, because every later step reads from `bumped` and `bumped` is empty.

No row becomes 409 `version_conflict`. The server cannot merge two versions of an arbitrary binary file, so the laptop's app keeps both: it downloads version 4 and commits its own edit as a new file, "report (conflicted copy)". That commit is quick, since the blocks are already stored. The user has some tidying to do and has lost nothing.

### Why the change number is a counter in a row

`changes` is what the other devices read. Each remembers the last `change_seq` it processed and asks for everything after it. The obvious source for that number is a database sequence, which is faster than updating a row in `accounts`. It also loses changes.

Suppose file 89 and file 90 are committed together. Transaction A draws 59 from the sequence and stalls. Transaction B draws 60 and commits. The phone asks for changes after 58, receives 60, and stores 60 as its position. Then A commits row 59. The phone never asks for it, and file 89 stays stale on that device until somebody edits it again. Sequence numbers are handed out in the order transactions ask, and rows become visible in the order they commit.

With the counter in the account's row, A's update holds the row lock until A commits. B waits, then takes the next number. We ran 80 concurrent commits over eight files of one account, and together with the three before them they produced changes 58 to 140 without a gap.

The price is that commits within one account are serial, a few hundred per second by Chapter 2's figure for a contended row. For one person's devices that is plenty. It would be the wrong choice for a shared folder with ten thousand writers, and I would say so before the interviewer does. Because the lock is on the account, the transaction does its long work first: block rows, then the version's block list, then this statement, then commit. Two rivals for version 4 collide on the block list's primary key first, so that insert uses `ON CONFLICT DO NOTHING` and leaves the verdict to this statement.

### Telling the other device

Polling every 5 seconds would satisfy N4, and 10 million devices doing it would send 2 million requests/s to learn that nothing happened. We push a small message carrying the new `change_seq` and let the device fetch the rest.

The push may be lost, and we let it be: N4 slips for one change, and the change survives. The push needs no outbox, because the `changes` row is already the durable record. A device that misses hint 58 and receives hint 59 asks for everything after 57 and gets both. Devices also ask when they reconnect and once an hour. If the hint says 58 and the answer stops at 57, the device has read from a lagging replica and asks again.

## Deep Dive: Deleting Blocks Without Deleting Someone's File

This is N5, and it is where I would expect a strong interviewer to push. Old versions pass their retention period and files are removed for good. At some point a block belongs to no version, and at 100 TB a day we cannot keep it forever. A collector has to delete it.

Here is the straightforward collector, running against an ordinary save:

1. The collector finds that block `9c1e` has no references.
2. A phone asks which blocks it must upload. The row for `9c1e` says `stored`, so the server answers "none".
3. The collector deletes the object.
4. The phone commits version 5, which names `9c1e`.

Version 5 is committed, looks healthy, and cannot be downloaded. The user finds out months later. Waiting a week before deleting makes this rare, and it still happens to a laptop that sleeps for eight days between steps 2 and 4.

What closes the gap is making both sides write the same row. A commit, inside its transaction, updates the `blocks` row of every block it names, if the row is `stored` or `condemned`: set `state` to `stored`, set `updated_at` to now. It takes the rows in hash order so two commits cannot deadlock. Removing an expired version touches its rows too, so the clock starts when the reference goes. The collector works in stages. A stored block without references whose `updated_at` is more than 7 days old becomes `condemned`. If it is still condemned a day later, the collector moves it to `deleting`, deletes the object, and finally removes the row. A `pending` row 7 days past its last URL is checked against storage and becomes `stored` or is removed.

```mermaid
stateDiagram-v2
  [*] --> pending: URL issued
  pending --> stored: object found
  pending --> [*]: no object after 7 days
  stored --> condemned: unreferenced for 7 days
  condemned --> stored: used by a commit
  condemned --> deleting: one day later
  deleting --> [*]: object and row removed
```
Figure 2. The life of a block. A commit can rescue it until deletion begins.

Now try to break it. If the commit gets to the row first, the collector's conditional update waits for the lock, sees a fresh `updated_at`, and changes nothing. If the collector gets there first, the commit waits, finds `condemned`, and sets the block back to `stored`. If deletion has begun, the commit finds `deleting`, a new `pending` row, or no row at all, rolls back, and returns 409 `blocks_missing`, and the client uploads the block again. Without the shared row there would be a third outcome. The collector's check for references cannot see a reference that another transaction has inserted and not yet committed, so it would condemn a block that was coming back into use.

The week and the day keep `blocks_missing` rare. Correctness comes from the row, which is the rule from Chapter 5 again: the clock decides when something may be claimed, and the claim itself decides who wins.

`deleting` exists because the object is outside our transaction. If the collector removed the row first and the object second, a device could be told the block is missing, attempt the upload, be refused because the old object is still there, and commit just before the object disappears. While a block is in `deleting`, a device that asks for it gets 409 `block_being_deleted` with a `Retry-After` of a few seconds. If the collector crashes halfway, the next run repeats the delete. A stalled collector could even send its delete after a device has put the block back. So the bucket has versioning on, `object_version` holds the ID found when the block was confirmed, and the collector [deletes only that version](https://docs.aws.amazon.com/AmazonS3/latest/userguide/DeletingObjectVersions.html).

I would also resist a reference counter on the block. It looks cheaper than searching `file_version_blocks` by hash. One missed decrement leaks storage, though, and one missed increment destroys a file, and a counter keeps no evidence of how it went wrong.

Deduplication stops at the account, which is why the object key begins with `account_id`. Sharing blocks across all accounts would save space, and it would let anyone learn whether somebody else already has a given file: send its hashes and see whether the server says "missing". Accepting less deduplication to close that channel is my judgement, and a private company archive could reasonably decide the other way.

## If the Interviewer Changes the Prompt

"Now the files are videos, and people watch them." It sounds like the same system with bigger files, but the requirements move. A video is uploaded once and never edited, so N3 and most of the sync machinery go. Playback has to start quickly on any device and any network, and that is the new hard part.

Uploading becomes simpler. With no small edits to exploit, S3 multipart does the whole job, and N1 and N2 still hold. The version commit turns into one row and one event: "original is complete".

The work moves behind the upload. The original must become several renditions, one per resolution and bitrate, each cut into short segments that a player can switch between. Encoding a long video from start to finish on one machine takes too long and loses everything if the machine dies. Netflix [described its move](https://netflixtechblog.com/rebuilding-netflix-video-processing-pipeline-with-microservices-4e5e6310e359) "from centralized linear encoding to distributed chunk-based encoding", and a [2021 paper on YouTube's pipeline](https://gwern.net/doc/cs/hardware/2021-ranganathan.pdf) describes "breaking the video into chunks, sending them to parallel transcoder worker services, and assembling the results into playable videos." The paper is also known for a gain of 20 to 33 times in performance per cost over a tuned CPU baseline. That came from custom chips, so do not credit chunking with it.

Chunks are Chapter 7's jobs. A ten-minute video cut into 10-second chunks with five renditions is 300 jobs, each writing to an output key derived from video, chunk, and rendition, so running one twice overwrites a file with an equivalent file. The video becomes playable when a manifest listing the segments is published, and publishing it last means nobody sees half a video. The transcoding chunks are cut by time, at points where decoding can start. Our 8 MiB upload blocks fall anywhere, so the two should not be confused on the whiteboard.

Segments never change after publishing, so a CDN can cache them for as long as it likes, and reads almost never reach storage. The metadata database gets quieter still.

In both versions of the prompt, the split is the same. Outside our servers, 100 TB a day moves between devices and a service built to hold it. Inside, a few thousand small requests a second change rows of a few hundred bytes, and those rows decide whether the 100 TB is still anybody's file.
