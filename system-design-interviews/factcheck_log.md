## 01장 (라운드 1)

### ❌ 정정
- 오프닝 일화: 회사가 "맞을 수도 있지만 면접의 취지를 떠올려 보라"고 한 대목이 원문에 있어 한 문장 추가, "we don't know what changed" → "we don't know what he said differently the second time" (실명은 계속 제외) — 근거: HN API 47247677
- "Those three codes follow an IETF Internet-Draft" → 상태 코드만 초안을 따르고 오류 이름은 이 책의 것 — 근거: draft-09 (2026-11-21)
- "I'd partition by user" → "I'd shard by user" — 한 프라이머리 안의 파티션은 크기 한계를 풀지 못함 (2장 표와 일치)
- "some then struggle to leave it" → "some occasionally struggle" — Barker 원문이 "occasionally"
- 설문 67명 중 FAANG 52명 명시 — 81%의 분모는 FAANG 응답자
- 목록 조회는 20행을 읽으므로 PK 조회 1건보다 비싸다는 단서 추가 / 미국식 철자 2건
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- IETF 초안 버전·시점 명기 확인
### ✅ 확인 (요약)
- 직접 인용을 원문 페이지·HN API와 대조: HN 4건, Amazon, King, Hello Interview delivery, interviewing.io, Teller, Barker
- C2 시간 합계 45분, C10 읽기 목록 계산 재계산 일치
### 미해소
- (없음)

## 02장 (라운드 1)

### ❌ 정정
- "the logs won't fit on a machine" → 디스크는 한 대에 붙일 수 있고, 막는 것은 IOPS; "batched into larger sequential writes" → 10:1로 묶어도 디스크 수백 개라 여러 대로 분산 — 근거: SRE Workbook 12장 원문
- "One Postgres takes either without strain" → Bitly 수치에만 해당. 1억/일은 ×5 피크 5,800/s로 계획값 5,000/s를 넘고 36.5 TB도 남음
- Bitly 256M "links" → "links and QR codes" — 근거: saneengineer 원문
- "A factor of ten went missing" → "crept in" (인쇄된 값이 10배 큼)
- 피크 배수 "3 to 5" → "2.5 to 5" — 4장·9장이 ×2.5 사용
- 캐시가 지연을 줄이는 경우에 "디스크까지 가야 할 때" 추가
- "2.41 ms per commit" → RDS 대상 테스트의 트랜잭션당 시간, 대부분 커밋 — 근거: Hostim 원문
- CAP 링크는 2002년 증명 논문이 아니라 Gilbert·Lynch의 후속 리뷰 → 문장에서 구분
- 두 개 표본 선택(Mitzenmacher): "waiting time" → 이상화한 대기열 모형의 "expected time in the system"; 세 번째는 상수 배 개선 — 근거: tpds2001.pdf 초록
### ⚠️ 약화·삭제
- 헬스 체크: "fails on every host ... removes your entire fleet" → "can fail / may remove"
- "Same as a trip across the zone" → "About" (200 µs 대 250 µs) / 한 행 경합 "do no better" → "do little better"
### 🕒 신선도
- (추가 없음)
### ✅ 확인 (요약)
- L4/L7: AWS NLB 문서(TCP 연결은 수명 동안 한 대상에 고정), ALB 문서(요청 내용으로 라우팅, WebSocket 업그레이드 지원)와 일치
- 헬스 체크: AWS Builders' Library "Implementing health checks"(로컬 점검만 밸런서에, 공유 의존성 점검의 위험, fail open), ALB 문서(연속 실패 임계값, 전체 비정상 시 전체로 전송). 원고에 링크 추가
- 진행 중 요청이 적은 쪽 선택: Envoy 문서의 least request(P2C, 기본 2개 표본)와 일치
- 지연 표 napkin-math README, OpenAI·Notion·Figma·Brewer·ClickHouse(8,133) 원문 확인; 나머지 용량 수치는 원장과 일치
- 계산 재계산 일치: 36.5 TB, 19/183개, 99/s, 63%, 43.2/86분, 5.6/13.9시간
### 미해소
- (없음)
## 03장 (라운드 1)

### ❌ 정정
- "`max-age=0` tells the browser to ask again every time" → "makes a browser's copy stale at once, so it has to ask again" — RFC 9111 4.2.1, 4.2.4 (저장 금지가 아니라 즉시 만료)
- "A purge withdraws the answer everywhere" → CDN의 모든 위치로 한정. `s-maxage`는 모든 공유 캐시에 적용되므로 회사 프록시에는 퍼지가 닿지 않고 300초가 상한 — RFC 9111 5.2.2.10
- 404 헤더 `s-maxage=30` → `public, max-age=0, s-maxage=30`. 404·410은 휴리스틱 캐시 대상이고 `s-maxage`는 브라우저(사설 캐시)에 적용되지 않음 — RFC 9110 15.1·15.5.5·15.5.11, RFC 9111 4.2.1. 정전의 `s-maxage=30`은 유지
- "three or four more replicas" → "three replicas and a spare … two more replicas" — 29,000/s ÷ 10,000/s, 이미 복제본 2대
- 멱등 재시도 비교 대상: URL만 → URL·만료·요청한 별칭 (같은 키, 다른 본문은 422라는 C4와 일치)
- 별칭 생성 후 퍼지: 커밋 → 퍼지 → 201 순서를 명시. 재시도도 다시 퍼지해야 함. 복제본 대기는 필요 없음(없다는 답은 프라이머리만 함)
- 퍼지 호출 실패 시 204가 아니라 503 (빠져 있던 실패 경로)
### ⚠️ 약화·삭제
- 301을 브라우저가 "as long as it likes" 보관 → "leaves the lifetime to the cache's own guess" — RFC 9111 4.2.2 (알고리즘을 정하지 않음)
- "no one could have asked for a code" → "very unlikely"
### 🕒 신선도
- (없음. Bitly 관찰은 날짜와 "한 번의 요청"이 이미 명시됨)
### ✅ 확인 (요약)
- 302 + `s-maxage`: 302는 휴리스틱 캐시 대상이 아니지만 명시적 신선도로 저장 가능 (RFC 9111 3절). `s-maxage`는 만료된 응답의 재사용을 금지하므로 "300초 뒤 소멸"이 성립
- 퍼지 경쟁(그림 2)과 커밋 → 재생 대기 → 퍼지 → 204 → 2차 퍼지 순서: 논리 추적으로 성립
- HN 50628485 인용: HN API 원문 일치. C10 계산 전부 재계산 일치
- SQL은 검증 스니펫과 일치. PostgreSQL 18.7에서 별칭 재시도(동시 실행 포함) 0행 후 조회로 원래 행 발견, 랜덤 코드 재시도 23505 재현
- Twitter Snowflake 원문은 봇 차단으로 열지 못함. 원장(web.archive.org 경유)으로 판정
### 미해소
- (없음)

## 04장 (라운드 1)

### ❌ 정정
- 의사코드 `delay = Retry-After + delay` → `Retry-After + random(0, Retry-After)`, 설명 문장 추가. 첫 재시도의 지터가 최대 100 ms라 같은 키의 워커 50개가 사실상 함께 돌아옴 (C6 "honour Retry-After, plus jitter"와 일치)
- 폴백 전환의 추가 버스트: 한 번 → 전환할 때마다. 장애 동안 Redis 버킷도 가득 참
- 비용이 5를 넘는 호출은 용량 5인 로컬 버킷을 통과할 수 없음을 명시 (Lua를 용량 5, 비용 50으로 실행해 거부 확인)
### ⚠️ 약화·삭제
- "new traffic only has to dip a little" → "below about 270", 예산이 없으면 150 미만 — 300 ÷ 1.1 ≈ 273, 150은 Bronson et al. 원문. 원문은 280 QPS에서 회복하려면 재시도를 20 QPS 미만으로 제한해야 한다고 하므로 예산 10%(28 QPS)만으로는 회복되지 않는다는 서술이 맞음
### 🕒 신선도
- (없음. RateLimit 초안 12, 2026-11-20 확인)
### ✅ 확인 (요약)
- 직접 인용 원문 일치: Google SRE Workbook, Figma, GitHub, Stripe
- 수치 원문 일치: Pokemon GO 50배·5배·20배, Cloudflare 49.5와 0.003%(4억 건), AWS 243배, 재시도 예산 10%, HotOS 2021 300/280/560, OSDI 2022 공개 보고 21건 중 50% 초과, DAGOR 25%와 20 ms, DynamoDB 전역 토큰 버킷
- C10 계산 재계산 일치. Lua는 검증 스니펫과 일치, Redis에서 다시 실행해 4,3,2,1,0 후 거부와 TTL 5초 확인
### 미해소
- (없음)

## 09장 (라운드 1)

### ❌ 정정
- "keep sessions, shopping carts, preferences, and messages in it" → messages 삭제 — 10장 메시지는 같은 설계의 별도 클러스터에 있고, 연 219 TB는 이 플랫폼의 10 TB에 들어가지 않는다 (계획 C10의 괄호 설명에도 messages가 남아 있음)
- "'only if the version is 7' needs one place where the current version is known" → "needs one agreed order of the writes to a key", 리더는 그 가장 단순한 방법 — 리더 없는 합의로도 조건부 쓰기는 가능하다
- "one failure away from refusing writes and two from breaking N2" → "two from losing acknowledged ones" — 쓰기 거부만으로도 이미 N2(5초 안에 재개)가 깨진다
- "a version number never repeats" → "within a region a key's version never repeats" — 비동기 리전 페일오버 뒤에는 로그 위치가 다시 쓰일 수 있다
- "(3, 2, 2)" → "(N, R, W) was (3, 2, 2)" — Dynamo 논문 원문의 순서
### 설계 논증 보강
- 두 번째 로그 대기가 타임아웃된 뒤: 항목이 확정되거나 리더가 바뀔 때까지 키 잠금 유지 (풀면 다음 if_version이 곧 바뀔 버전과 비교돼 N3 위반)
- 새 리더는 자기 epoch의 항목을 먼저 커밋한 뒤 쓰기를 받는다 — Raft 논문 8절(no-op). 리스 대기에 시계 속도 차 여유 추가 — 같은 절 "assumes bounded clock skew"
- 리전 페일오버 전에 첫 리전을 멈춘다 (고립됐을 뿐이면 과반이 살아 있어 계속 확인 응답을 준다)
- R+W>N 반례: 읽는 쪽이 최신값을 과반에 되쓰면 이 틈은 닫힌다는 점 명시
- 목록 엔드포인트가 양방향 정렬과 `consistency`를 받는다고 명시 (10장의 새 소유자·따라잡기 읽기에 필요)
### ✅ 확인 (요약)
- 원문 확인: Dynamo (3,2,2)·99.94%·sloppy quorum·"R + W > N yields a quorum-like system", Raft 투표 제한·리스, DynamoDB 2022 GAC·3중 2 쓰기 쿼럼·리더 리스, Karger 인용, bounded loads의 Vimeo 1.25, Discord 2017(20초)·2023 인용 2건, Cassandra 인용, DynamoDB 파티션 3,000/1,000
- 계산 전부 재계산, C10과 일치
### 미해소
- (없음)

## 10장 (라운드 1)

### ❌ 정정
- "a partitioned store with the shape we built in Chapter 9, in a cluster of their own" → 9장의 저장소(파티션마다 리더, 복제본 셋)를 별도 클러스터로 운영한다고 명시, 이유 추가
- 뒤처진 복제본이 페이지를 일찍 끝내는 경우: "클라이언트가 알아챈다" → 소켓으로 더 큰 번호를 이미 받은 때만 가능. 재접속 뒤 따라잡기의 마지막 페이지는 리더에서 읽도록 함
- "Dense numbers let us take the cheap read" → 과거로 스크롤할 때로 범위 한정
### 설계 논증 보강
- 새 소유자가 최신 seq를 찾는 방법이 없었음 → 구성원의 최대 last_read_seq에서 빈 버킷까지 전진
- 응답 없는 게이트웨이: 50 ms 뒤 ack하고 끝이면 마지막 메시지가 영영 안 보일 수 있음 → 백그라운드 재시도, 죽은 게이트웨이의 클라이언트는 재접속해 따라잡음
- 등록이 먼저, 따라잡기가 나중 (반대면 그 사이 메시지가 누락)
### ✅ 확인 (요약)
- 조건부 삽입·stale owner·타임아웃·동시 1건 삽입 추적: 9장의 if_version 0과 409, 2/3 로그, 리더 강한 읽기와 일치
- 원문 확인: Discord Maxjourney 인용·passive·relay, Discord 10일/100 MB, Slack 채널 서버 20초 미만, AWS Kinesis 인용·스레드, Netflix 인용과 200,000/400,000
- 계산 전부 재계산, C10과 일치
### 미해소
- (없음)

## 13장 (라운드 1)

### ❌ 정정
- 체크포인트 내용에 "results waiting to be written" 추가, 그림 2의 두 메시지도 "to write 12:04 = 1840"으로 수정. 원고대로면 체크포인트와 싱크 쓰기 사이에 죽었을 때 결과가 사라짐. 두 충돌 지점(쓰기 전, 쓰기 후)을 모두 설명하고 "a completed checkpoint"로 명시
- 배치 행에 revision 1000을 명시. 같은 조건이 배치에도 적용됨: PostgreSQL 18.7에서 revision 0인 배치 쓰기는 0행(1,852 그대로), 1000이면 1행 — 정전 S14 기대값과 일치
- 24시간 중복 제거 창의 이유: "파일에 머문 이벤트" → Flink 상태 TTL은 처리 시간 기준만 지원. 5분 넘게 늦은 이벤트는 어차피 따로 빠지므로 원래 이유는 성립하지 않음 — Flink 문서(Working with State)
- 2단계 집계: 늦은 클릭은 차이만 보냄. 누적값을 다시 보내면 둘째 단계가 이중으로 셈
- 일일 비교 지표: 배치가 스트림 행을 덮어쓰므로 덮어쓰기 전에 스트림 합계를 저장
- 원시 이벤트 폴더는 event_time 기준 시간별 / 14.4 GB에 "50 bytes each" 명시 / 미국식 철자 1건
### ⚠️ 약화·삭제
- N2의 한계 명시: 클릭 서버 디스크가 전송 전에 죽으면 그 클릭은 유실되고 과소 청구
- N1의 130초는 정상 운영 기준. 충돌 뒤에는 따라잡을 때까지 넘을 수 있음. 남는 50초에 체크포인트 완료 시간 포함
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- Flink stable 문서: Watermark(t) 정의, 입력 중 최솟값, 유휴 입력, 늦은 요소는 기본 폐기, 허용 지연 안에서 재발화, 재생 가능한 소스와 트랜잭션 또는 멱등 싱크
- 리비전 역전 사례(1,845 → 1,849 → 재실행 revision 1, 1,852 거부)를 PostgreSQL 18.7에서 재현
- C10 계산 재계산 일치. Dataflow·Photon·Uber·HN 인용은 원장(원문 대조 완료 표시)과 일치. Uber 페이지는 406으로 직접 열지 못함
### 미해소
- (없음)

## 14장 (라운드 1)

### ❌ 정정
- `[원장 오류]` "In 1999 ... Mercator ... 50 million documents a day" → "In December 2000". 링크된 PDF는 Najork·Heydon, "High-Performance Web Crawling", SRC Research Report 173 (2001-09-26)이며 수치는 2000년 12월 시작한 17일 크롤. 1999년 World Wide Web 논문이 아님. 참고문헌 항목도 고쳐야 함
- "950 pages/s on a single node" → "per node" (12노드 클러스터의 노드당 값) — 원문
- 1장 인용의 대소문자: "Okay" → "okay"
- 크롤러 임대: 토큰은 우리 행만 보호하고 호스트는 보호하지 않으므로(7장) 임대가 가져오기 시간보다 훨씬 길어야 함을 추가. 없으면 N2(호스트당 동시 1건)가 깨짐
### ⚠️ 약화·삭제
- RFC 9309의 24시간: "should not normally" (SHOULD NOT, robots.txt에 닿지 못할 때는 예외)
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 다른 장에 대한 서술을 1-13장 초안과 대조: 요구사항 표 12행, 네 가지 청구의 시간 제한과 식별자, `if_version`(9장), `base_version`(11장), 7장의 임대와 토큰, 1장 시간표와 "I don't know" 인용, 마지막 절의 회고
- 386/s, 580/s, 116일 재계산 일치. RFC 9309의 5xx 시 전체 금지 확인
### 미해소
- (없음)
## 05장 (라운드 1)

### ❌ 정정
- 중복 이벤트 처리 "matches nothing → nothing to do" → 주문 상태를 읽어 판단. 취소된 주문에 늦게 온 결제를 버리면 돈만 받는다. `cancelled` → `refunding` 전이를 본문·Figure 2에 추가
- 확정 `UPDATE`는 잠금 순서를 보장하지 않아 만료 좌석의 재점유와 데드락 가능 → 먼저 `ORDER BY seat_id FOR UPDATE`로 잠근다. 근거: PostgreSQL 18.7에서 순서를 강제해 데드락 재현(자연 경합 300회에서는 발생하지 않음)
- "two expected"의 근거가 스키마에 없음 → `holds.seat_count` 추가. 롤백과 `refunding` 전이가 별도 트랜잭션임을 명시
- 감사 쿼리가 한 방향만 검사 → 보류한 수보다 좌석이 적은 확정 주문도 검사
- `POST /orders`가 좌석의 `hold_id`를 확인, 환불 재시도는 같은 키, 대기실 티켓에 그룹 서명
- "Redis counters, which were fast" → "which handled the concurrency well" — 근거: Shopify 원문 "Redis handled concurrency fine"
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- PostgreSQL 18 문서: `deadlock_timeout` 기본 1초, READ COMMITTED의 WHERE 재평가
- PostgreSQL 18.7 실행: 늦은 결제와 재점유의 양방향 경합, 미판매 좌석 부분 인덱스 사용
- Kung·Robinson, HN 41895613, Shopify 직접 인용 원문 일치. Stack Overflow 40749730, Cloudflare 내용 일치. 계산은 스크립트로 재계산해 C10과 일치
### 미해소
- (없음)

## 06장 (라운드 1)

### ❌ 정정
- 키 인계: 첫 서버가 아직 처리사를 기다리는 경우를 추가. 첫 서버의 성공 기록은 `claims = 1` 불일치로 롤백되고, 새 소유자가 같은 처리사 키로 같은 답을 받아 `claims = 2`로 기록
- `unknown`은 `started` 위에만 쓴다 — 조건 없는 쓰기가 `succeeded`를 덮는 것을 PostgreSQL 18.7에서 확인
- 처리사의 "같은 키 처리 중" 응답은 거절이 아니라 `unknown` 유지 — 근거: Stripe 문서의 409 안내
- 키 삭제는 `claims = 1`일 때만, 결제·시도 행과 함께
- 복구 워커에 카드 토큰이 없음 → `payment_attempts.payment_method_token` 추가
- 처리사 키 보관 기한(24시간) 뒤 반복은 새 청구 → 23시간이 넘은 시도는 반복하지 않고 대사로 넘김(23시간은 이 책의 선택)
- N4 "within 24 hours" → 처리사 하루 마감 기준. 일 1회 파일로는 발생 시점 기준 24시간을 지킬 수 없음
- 환불의 `unknown` 상태가 `refunds` 스키마와 불일치 → `refund_id`를 처리사 키로, 답이 올 때까지 `processing`
- 환불 합계는 잠금과 별도 문장으로 — 한 문장이면 앞 환불이 보이지 않음을 PostgreSQL 18.7에서 확인
- `unknown` 경보에 리스가 지난 `started`도 포함, outbox 순서 근거를 "update"에서 "lock"으로
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음, IETF draft-09·PostgreSQL 19의 2026년 11월 표기 확인)
### ✅ 확인 (요약)
- HN 22312172·22312292, Brandur Leach, Airbnb, InfoWorld, Stripe, Saltzer 외, Twilio 직접 인용 원문 일치. Stripe 99.99%·4일, Twilio 1.4% 일치. 계산은 스크립트로 재계산해 C10과 일치
### 미해소
- (없음)

## 05장 (라운드 1 보충)
- 위 데드락 항목의 자연 경합 횟수 정정: 선잠금 없이 150회, 선잠금을 넣고 150회. 양쪽 모두 데드락 0건이며, 데드락은 순서를 강제한 실행에서만 재현됐다.

## 11장 (라운드 1)

### ❌ 정정
- 남은 마커(S3 체크섬): 서명된 `x-amz-checksum-sha256` 헤더로 확정. SigV4는 `x-amz-*` 헤더의 서명을 요구하고, 불일치 시 S3가 `BadDigest`로 실패시킴. `If-None-Match: *`는 기존 객체가 있으면 412. 근거: AWS using-presigned-url, checking-object-integrity-upload, conditional-writes, IAM SigV4 문서 (2026-12-25 열람)
- 같은 버전을 두고 겹친 커밋: 원고 순서(블록 목록 → S11 문장)로는 패자가 0행이 아니라 23505로 실패 (PostgreSQL 18.7에서 재현). 블록 목록 INSERT에 `ON CONFLICT DO NOTHING` 추가, 패자 0행 확인
- 커밋은 `stored`·`condemned` 행만 갱신한다고 명시. `pending`을 받아 주면 업로드되지 않은 새 행을 참조할 수 있음. 확인 뒤 `stored` 표시도 행이 바뀌지 않았을 때만
- 버전 제거 시에도 블록 행을 갱신. 아니면 오래된 블록은 참조가 사라지는 즉시 `condemned`가 되어 "7일"이 성립하지 않음
- 7일 지난 `pending` 행 처리 추가 (본문·그림 2). 원고에는 회수 경로가 없었음
- 멈췄던 수거기의 늦은 DELETE가 다시 올라온 객체를 지울 수 있음 → 버킷 버전 관리 + `object_version` 열, 그 버전만 삭제. 근거: AWS DeletingObjectVersions [정전에 없던 열]
- multipart 비교표 "upload again" → 범위 복사(UploadPartCopy)도 가능. 블록을 택하는 이유 보강
- 재시도 비교 대상: "이미 저장된 블록 목록" → 이 요청이 만들었을 버전의 목록
- `GET /v1/files/{file_id}`가 지정 버전도 받음 (이전 버전 복원 요구를 충족할 경로가 없었음), `POST /v1/block-uploads`에 409 `block_being_deleted` 표기
### ⚠️ 약화·삭제
- 푸시 유실 시 그 변경 하나는 N4의 5초를 넘길 수 있음을 명시
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 직접 인용 원문 일치: HN 19475702(API), AWS presigned URL, Netflix(archive), YouTube 논문 PDF. Dropbox 4 MB·SHA-256·need blocks 확인
- 20-33배: 논문 초록 확인, "성능/비용" 표현은 원장 기준
- C10 계산 재계산 일치 (144·5,961 블록, 5.6시간, 839 MB, 9.26 Gbit/s 등)
- 수거기와 커밋의 네 가지 순서를 PostgreSQL 18.7에서 실행: 참조된 블록이 지워지는 경우 없음 (S3 쪽은 문서와 논리 추적으로만 확인)
### 미해소
- (없음)

## 12장 (라운드 1)

### ❌ 정정
- "most searches touch one cell" → 면적 기준 약 5분의 2만 한 셀. 해상도 5 평균 셀 252.9 km²의 내접 반지름 8.54 km, ((8.54-3)/8.54)² = 0.42. 도심 셀이 한 노드를 넘으면 더 쪼갠다는 문장 추가
- 거절·만료 뒤 "다음 후보에게" → 다시 검색. 15초 지난 후보 목록은 N2(20초)를 어김. C10의 "운행당 검색 약 2회"와도 일치
- 취소와 수락의 교차: 취소는 운행을 먼저 읽어 잠글 기사를 정하고, 그 사이 수락되면 0행을 보고 다시 시작. 상태를 한꺼번에 받는 취소는 기사를 `on_trip`에 남김 (PostgreSQL 18.7에서 재현)
- 중복 이벤트: "같은 결제가 된다" → 409와 기존 `payment_id` (6장과 일치)
- 복구 스윕이 느린 원래 프로세스와 겹치면 한 운행에 제안이 둘 나갈 수 있음을 명시 (N3는 유지)
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 직접 인용 원문 일치: HN 22831797(API), Uber H3, Uber Fulfillment(archive)
- C10 계산과 파생 수치 재계산 일치 (222 m, 2.16 TB, 38셀, 60샤드, 34,800/s, 232,000/s)
- PostgreSQL 18.7 교차 실행: 늦은 수락 두 경우, 재제안 뒤 늦은 수락, 취소 뒤 수락, 중복 수락. 원고 서술과 일치. Redis 스니펫은 검증 기록과 대조
### 미해소
- (없음)

## 07장 (라운드 1)

### ❌ 정정
- 뉴욕의 02:30이 "가을에 두 번 온다" → 봄에는 02:30이 없고, 가을에 두 번 오는 것은 01:30 — 근거: tz 데이터베이스(2026-03-08, 2026-11-01)로 계산. 가을에 반복되는 구간은 01:00-01:59
- `IN` 하위 쿼리 재실행 실험의 비활성화 목록에 materialization 추가 — PostgreSQL 18.7 재실행: 원고의 목록만으로는 Materialize 노드가 끼어 2건, `enable_material`까지 끄면 20건 중 20건. CTE는 같은 설정에서 2건. `[원장 오류]` verified_snippets.md S8의 Trap 문단에도 같은 설정이 빠져 있음
- `?`의 뜻 "any value, you choose"는 원문에 없는 문구 → 따옴표 제거 — 근거: SRE Book 24장 원문
- "thousands of commits become a few hundred" → "23,100 … become 500" — 재계산
- DynamoDB 단락 "Its check" → "The first process's check" (지시 대상이 두 번째 프로세스로 읽힘)
- 그림 1 캡션 "nothing else holds state" → 작업 상태로 한정 (할당량 카운터가 Redis에 있음)
### 설계 논증 보강
- 1초마다만 가져오면 빈 슬롯이 평균 0.5초 놀아 처리량이 2,000/s로 피크 2,310/s에 못 미침 → 밀린 동안에는 슬롯 10개가 비면 다시 요청 (약 230회/s, 합계 4,850/s)
- 테넌트 할당량을 분당 30,000에서 초당 500으로(같은 비율). 분 단위면 30,000건이 09:00:00에 몰려 다른 테넌트가 12초 밀려 N1 위반. cron planner도 같은 카운터 사용
- 세 번째 시도부터 별도 풀이라면서 일반 워커의 조회에 조건이 없었음 → `attempts < 2`
- `job_history` 이동 기준: 스키마에 종료 시각 열이 없음 → 성공·취소됐고 `run_at`이 하루 넘은 작업. `dead`는 `jobs`에 남음
- 부분 인덱스 비용에 autovacuum 단서, 리스 갱신은 워커당 한 문장, 리스 만료 뒤 회수 주체는 reaper, 1-2초 지연은 놓친 실행이 아님
### ✅ 확인 (요약)
- 파티션 테이블의 유니크 제약은 파티션 키를 모두 포함해야 함: PostgreSQL 18 문서 5.12.2.3, 18.7에서 오류 재현
- Kafka share groups: 4.4 업그레이드 문서 "production-ready in Apache Kafka 4.2"
- 원문 대조: Dropbox 95%·at-least-once, garbagecollected 375/208/652(단일 실행, 연결 실패 29 추가), AWS 인용, HN 33934679, SRE Book 인용, Gray & Cheriton, Chubby, Redis 문서, SQS 15분·30초
- C10 계산 재계산 일치
### 미해소
- (없음)

## 08장 (라운드 1)

### ❌ 정정
- Facebook 2010 원인: 캐시만 잘못된 것처럼 서술 → 영속 저장소의 설정값을 바꾼 것이 무효로 판정됐고, 모든 클라이언트가 고치려고 데이터베이스를 조회. 값이 고쳐진 뒤에도 순환이 이어졌고, 해당 데이터베이스 클러스터의 트래픽을 끊느라 사이트를 내림 — 근거: engineering.fb.com 원문
- Bluesky 96%: "p99 latency" → 게시물 하나의 전체 팬아웃 p99 시간 — 근거: jazco.dev 원문
- 삭제 경쟁 뒤 남는 시간 "up to an hour" → TTL까지, 약 한 시간 (TTL이 1시간 ± 10%)
### 설계 논증 보강
- 동시 요청 수 제한은 초당 읽기를 보장하지 않음 → 초당 읽기 수로 제한 (N4). 타임라인 재구성도 같은 10,000/s 안에 포함
- 커서는 "사용자가 본 마지막 글"이 아니라 페이지의 마지막 ID (삭제로 빠진 글이 끝에 있으면 어긋남)
- 재구성의 두 번째 조회: "더 새로운 것" → 최근 1분치. ID 순서와 커밋 순서가 다를 수 있음
- 팔로우·언팔로우가 타임라인에 반영되는 경로가 없었음 → 타임라인을 지우고 다음 읽기에서 재구성
- 샤드당 워커 번호 16개 → 글 서버는 최대 16대임을 명시
### ✅ 확인 (요약)
- 원문 대조: Facebook 인용, Slack 인용과 샤드 키 원인, Memcache 17K/1.3K(일주일, 취약한 키 집합), Feeding Frenzy, Kafka 인용, High Scalability 5분/3,100만(2차 자료로 표기됨)
- X 인용은 원문 페이지가 자동 접근을 막아 직접 열지 못함. 검색 결과의 본문 발췌와 원장이 일치
- C10 계산 재계산 일치 (2^53은 24.9일)
### 미해소
- (없음)

## 통합 원고 (라운드 2)

범위: editor_notes.md Round 2에서 바뀐 문단과 거기에 기대는 문단 (2·6·8·10장 전체, 1·5·7·9·11·12·14장과 부록 A의 관련 문단). 수치는 스크립트로 재계산.

### ❌ 정정
- 2장 승격 규칙: "로그를 비교해 긴 쪽을 승격"만으로는 부족 → 비교하기 전에 두 대기 서버를 옛 프라이머리에서 먼저 끊는다. 죽지 않고 느려진 프라이머리는 비교가 끝난 뒤에도 다른 대기 서버의 확인을 받아 커밋을 승인할 수 있고, 그 커밋은 승격 때 사라진다 — 근거: PostgreSQL 18 문서 19.6(`ANY num_sync`는 목록 중 아무 num_sync대), 26.2.8.4
- 6장 대사 표 1행: "`unknown` or nothing" → `started`·`declined` 추가, 처리 조건에 "already paid" 추가. 새 2행이 시도를 `declined`로 닫으므로, 뒤늦게 파일에 나타난 청구를 받아 줄 행이 필요하다
- 6장 대사 표 2행: `started` 추가(워커가 23시간 넘게 멈추면 `started`로 남는다). 기준일 "that day" → 마지막으로 보낸 날. 23시간 규칙 때문에 마지막 재시도는 생성 다음 날일 수 있다
- 6장: 부재로 닫는 것은 증명이 아니라 판단임을 명시. 우리 쪽 재전송은 23시간 규칙이 막지만, 처리사 대기열의 사본이 늦게 실행될 수 있고 그때는 1행이 잡아 환불한다
- 10장 새 소유자 절차: 읽음 위치가 하나도 없으면 버킷 0에서 시작. 한 칸씩 가면 3,300만 건 대화에서 3,300회(회당 5 ms로 약 16.5초) → 보폭을 두 배씩 늘린 뒤 좁혀 약 24회(약 0.12초). 버킷에는 빈틈이 없으므로 성립
- 10장 오래된 버킷 이동: 표시를 남기지 않으면 새 소유자가 옮겨진 버킷을 빈 것으로 보고 번호를 다시 매길 수 있음(N3 위반) → 표시를 남긴다
- 10장 `gateway` 키 사본: 1초 주기라 새 게이트웨이의 사용자가 최대 1초간 오프라인으로 취급됨 → 새 게이트웨이는 키를 쓰고 2초 뒤에 접속을 받는다
- 8장 글 캐시: 메모리 근거 추가 (하루치 글 20M × 1 KB = 20 GB, 노드 하나 50 GB)
### ✅ 확인 (요약)
- 2장: 존 간 왕복 1 ms + 대기 서버 디스크 1 ms = 2 ms. 1/(2.41 + 2) ms = 227/s → "about 230". 5,000/s × 4.41 ms = 22개 진행 중. 프라이머리가 로컬에 먼저 쓴 뒤 보내므로 더하는 것이 맞고, 행 잠금은 대기가 끝날 때까지 유지됨
- 1·3·5·6·7·8·11·12장은 새 규칙과 어긋나지 않음 (7장 4,850/s < 5,000, 11장 계정당 "a few hundred")
- 10장: 조회 347,000 + 쓰기 111,000 = 458,000/s, 샤드 8개에 43,400·57,300/s, 재등록 1,000만 ÷ 8 ÷ 60 s = 20,800/s. 폭풍과 샤드 손실이 겹쳐도 78,100/s로 계획값 이내
- 10장 읽음 위치: 23,200·69,400/s. 메시지와 합쳐 복제 포함 417,000 쓰기/s, 9장 노드 기준 약 7대로 디스크가 정하는 789대보다 훨씬 적음. 1,000명 그룹은 3초 합치기 기준 333/s로 파티션 상한 1,000 이내. 9장의 목록 API로 읽을 수 있고, 위치는 저장된 최신 번호를 넘지 않으므로 하한 성립
- 8장: 696,000/s → 7노드, 8대 중 하나를 잃으면 99,400/s. 타임라인 최대 100,000. 12장 76,000/s
### 미해소
- (없음)
- 참고(범위 밖, 고치지 않음): 10장은 "다른 사람이 어디까지 읽었는지 본다"를 기능 요구사항으로 두지만, 그 값을 클라이언트에 돌려주는 엔드포인트나 프레임이 없다
