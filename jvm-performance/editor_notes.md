# 편집 메모

정본은 `04_manuscript.md`다. 장 파일(`chapters/*_final.md`)은 고치지 않았으므로 여기서 다듬은 내용은 원고에만 있다.

## 통권 변주 표

| 장 | 오프닝 기법 | 클로징 형태 | 최다 반복 말버릇 (횟수) |
|----|------------|------------|------------------------|
| 1 | 상황 가정 (팀이 넘겨받은 서비스와 티켓) | 독자에게 예측 과제 | 문두 So (3) |
| 2 | 앞 장 과제의 답 (143.9 MB) | Key Points | worth (5) |
| 3 | 흔한 통념 뒤집기 (`new`) | 질문으로 끝맺음 | 문두 So (4) |
| 4 | 질문 (왜 쓰레기를 보지 않나) | Key Points | 문두 So (3) |
| 5 | 앞 장의 세 손잡이에서 이어감 | Key Points | worth (2) |
| 6 | 배포 장면 | 다음 측정 장에 가져갈 주의 | at all (3) |
| 7 | 정의 바로잡기 (`-Xmx`) | Key Points | Read (3) |
| 8 | 상황 가정 (p99 40 ms와 고객 메일) | 점수표를 읽는 규칙 | Here (3) |
| 9 | 연구 일화 (2010년 프로파일러 네 개) | Key Points | worth (3) |
| 10 | 새 요구사항 (소포 두 배) | 다음 장 소재를 가리키는 한 문장 | worth (3) |
| 11 | 코드가 하는 일 묘사 | 손대지 않은 것의 목록 | 문두 So (3) |
| 12 | 운영팀 일화 (열흘마다 재시작) | Key Points | There is (3) |
| 13 | 앞 장의 결말이 뒤집힘 | 스스로 물을 질문 | nobody (4) |
| 14 | 실제 장애 기록 (Allegro) | Key Points | 문두 So (3) |
| 15 | 장애 장면 (OOMKilled) | Key Points | 문두 So (3) |
| 16 | 상황 가정 (금요일 오후) | 티켓 답장 | worth (3) |

상황 가정 오프닝은 16장 중 3장(1·8·16)이다. 아래 수치는 수락 게이트 전 기준이다. 말버릇은 책 전체에서 nobody/no one 39→19, somebody 20→3, surpris* 11→5로 줄였다(장 최종본 대비, 코드 제외). worth 23은 장당 두 번꼴이라 두었다. 게이트의 권고로 문두 So를 31→13, look at을 그 절반가량 줄였다.

## 줄이거나 합친 곳

- 5장: "Inside One Pause" 절을 한 문단으로, Shenandoah·CMS 절을 짧게.
- 7장: reserved/committed 설명, arena의 세 가지 뜻, 합산식(문장으로). 15장의 되풀이 설명도 함께 줄임.
- 11장: 드문 분기 이야기는 6장에 한 번만. 겹치던 코드·출력과 JDK 27 상자를 뺌.
- 13장: 7장과 겹치던 Stüfe·Oracle 인용. 14장: 8장과 겹치던 Blackburn 설명. 10장: 2장과 겹치던 히스토그램 명령.
- 9·12장의 마지막 문단을 Key Points 앞으로 옮기고 "Two Leads", "An Alert for the Next Leak"라는 소제목을 붙임.
- 측정값, 단서, Spring 대목은 빼지 않았다.

## integration_notes.md 처리

- 전부 원고에 반영했거나, 장 최종본에 이미 맞게 들어 있음을 확인했다.
- Pressler 소개는 3장 한 번. Manes 인용은 12장 한 번이고 16장은 12장을 가리킨다.
- 16장 답장의 ledger는 12장의 하루(scan 약 250,000개) 기준 하루 약 2 MB. "125 MB a day"는 원고에 없다.

## 새로 쓴 기술 문장

장 최종본에 없던 기술 진술이다. 낱말만 바꾼 문장은 넣지 않았다.

1. 5장: "The likely reason is that since JDK 22 G1 can go back to regions it failed to empty earlier (more on those failures below) in any young collection." 뒤에 "We didn't trace it."가 붙는다. — 근거: factcheck_log 05장
2. 9장: "With `--total` the allocation profile counts bytes; without it, samples." — factcheck_log 부록 B, 부록 B 본문
3. 9장: "(The `default` settings leave out one thing you may miss in Chapter 12, the allocation stacks of old objects. Only `profile` records them.)" — integration_notes
4. 11장: "a single object that escapes on an unusual path can bring back the allocation for every call" — 6장 측정(`mergedObject`)을 다시 말한 것
5. 11장: "Headers are shorter on JDK 27, so compare it only with a figure from the same JDK." — 2장·JEP 534, 뺀 JDK 27 상자의 요약
6. 11장: "If you compare the two GC logs, the cause of the pauses has changed as well, from `G1 Evacuation Pause` in release 1.1 back to the `G1 Humongous Allocation` that Chapter 5 found in 1.0. In 1.1 the estimate filled the young generation before anything else could happen." — 앞 문장은 `example/out/P49-scoreboard-*/gc.log`에서 확인. 뒤 문장은 최종본의 설명을 줄인 추론
7. 12장: "At 250,000 scans a day it grows by about 2 MB daily." — integration_notes (8 B × 250,000)
8. 12장: "`BASIC` blanks strings but leaves numbers such as `long` fields; `FULL` blanks those too." — integration_notes, factcheck_log 부록 B
9. 16장: "On a day like the ones we replayed, that's about 2 MB." — 7번과 같음
10. 부록 B: "The line that allocated each object is recorded only with the `profile` settings." — 3번과 같음
11. 7장: "Within any one range of memory, reserved is at least as large as committed, and committed at least as large as resident." — 최종본의 부등식을 한 영역 안으로 한정해 다시 씀
12. 14장: "A tool that adds up CPU time in pauses reports close to zero for ZGC, which is true and useless." — 최종본의 "zero"를 "close to zero"로 약화
13. 부록 A(`AOTMode`): "for tests, not production" — integration_notes
14. 서문: "The baseline is JDK 25, the current long-term support release, with Kotlin 2.5.0 and Spring Boot 4.2.1." — 계획의 기준 버전
15. 서문: "All numbers come from one laptop, and the Linux and container runs from a virtual machine on it. Trust the counts and the heap sizes, which hardly change when we repeat a run. Take the times as a direction only." — 1장, 계획의 "수치를 읽는 법"

## 수락 게이트 뒤 새로 쓴 기술 문장

`05_acceptance.md` 라운드 1의 조치와 권고로 넣거나 고친 문장을 원고 그대로 옮겼다. 파일 이름은 `example/captures/` 기준이고 `out/`은 `example/out/`이다.

1. 서문: "The example code isn't distributed with the book; the excerpts printed here are enough to follow every chapter." — 배포하지 않는다는 저작자 결정
2. 5장: "a file from Flight Recorder, the event recorder built into the JDK (Chapter 9)" — 9장 본문
3. 5장: "Going from 1.3 to 4 times the live set made stalls 63 times rarer in this run and 41 times in a second one, and the same work finished sooner." — P13-zgc-headroom 11,346/181 = 62.7, -run2 9,036/221 = 40.9
4. 5장 Key Points: "ZGC trades pauses for a larger live set, more CPU (a little in our run; Chapter 14 counts the GC threads alone), and headroom." — P10a 4.05 s, P12a 5.30 s, P44
5. 7장: "and Micrometer, the metrics library that Spring Boot uses, as `jvm.buffer.memory.used`" — 12장·부록 B 본문
6. 10장: "With a fixed heap size, heap you save often doesn't show up in the size of the process." — P49-scoreboard RSS 열
7. 10장: "RSS moved by only 45 MB, no more than release 1.0 differs from one run to the next, because G1 still lets the heap fill to about 450 MB before it collects, and with `-Xms512m` it keeps every page it has touched." — out/P49-scoreboard-1.1*/gc.log: 수집 전 최대 447~448 MB
8. 14장: "the code removed 41% of 1.4's, or 31 of those 46 MB/s." — 기존 문장에서 RSS 부분만 뺌
9. 14장: "The last row holds a surprise we hadn't written a prediction for: the flag saved about as much resident memory as the code did." — P42-goal-200ms, P43-region-8m, P43-streaming(+run2)
10. 14장: "Over two runs it was 112 and 143 MB less with the flag, 125 and 113 MB less with release 1.5." — RSS 591/583, 479/440, 466/470 MB
11. 14장: "The likely reason is the same for both. Release 1.4 let the heap fill to 510 MB at one point, and the other two never went beyond 340. Heap that is never touched isn't resident." — 같은 여섯 실행의 out/*/gc.log: 수집 전 최대 510, 332, 338~339 MB. 원인은 추론이라 likely로 적음
12. 14장: "What only the code removed, then, is the allocation, and neither change made the pauses shorter." — P43 표: 정지 합계 8.3, 32.5, 16.3 ms
13. 14장: "The flag got rid of a frightening line in the log and made the pauses a few milliseconds longer." — P43: 최장 2.0 대 5.6 ms
14. 14장: "Set the region size when the large arrays come from code you can't change *and* you have measured a reason: evacuation failures or full collections in the log, or resident memory you want back." — 위 측정에서 나온 권고
15. 14장 결정 기록: "saved as much RSS as release 1.5 did" — 위와 같음
16. 14장: "They also don't contradict the "little" of Chapter 5. There we counted all CPU outside the working thread of a busy program, JIT compiler included; here we count only the GC threads, in a service that leaves them nearly idle. The ratio is large and the amount small: 19 ms per second is under two percent of one core." — P10a, P12a, P44-Z-512m-run2 18.6 ms/s
17. 15장: "It reads the limits from its cgroup, the Linux kernel's mechanism for limiting a group of processes, and derives its defaults from them, a process called ergonomics." — 용어 풀이
18. 15장: "Compare `VmRSS` in `/proc/<pid>/status` with NMT's committed total, under load and with `AlwaysPreTouch` on." — 7장 "Explaining Your Own Gap" 4번
19. 15장: "Without pre-touching, a small difference proves nothing: heap that is committed but untouched can hide arenas of the same size. In that case, find the arenas in `smaps` (Chapter 7)." — 위와 같음
20. 15장: "It fell to about 490 with release 1.5, because G1 no longer filled the whole heap, but once `AlwaysPreTouch` has touched every page, even that saving is gone. The dependable way to a smaller bill is a smaller heap." — P49-scoreboard-1.5 RSS 486/475/484, 1.7 492/492/490 MB, 수집 전 최대 338~339 MB. 뒷부분은 플래그의 동작에서 끌어낸 추론이며 S 설정에 이 플래그를 켜고 재지는 않음
21. 15장: "It survived our 30 seconds and answered every request, the tracking page with a p99 below 2 ms, but it was hard work." — P49-pod-1.0(+run2): 5xx 0, no answer 0, page p99 1.14/1.70 ms
22. 15장: "Check it as well when latency jumps while the pauses stay short. One of our runs in the 512 MB pod was throttled even with two CPUs, and Chapter 16 shows what that did to it." — P49-pod-1.7-run2
23. 15장 Key Points: "Budget the whole process, and compare RSS with NMT's total under load, with the heap pre-touched." — 위 2단계와 같음
24. 16장: "The work differs far more when both releases have to live in the 512 MB pod." — P49-pod-*
25. 16장: "Release 1.7 paused 9 times in each of three runs, never had an evacuation failure, and came down to 52 MB under this load, which asks for no labels. It used 0.21 to 0.29 cores, where 1.0 used 0.34 and 0.63." — P49-pod-*
26. 16장: "Latency in the pod doesn't separate the two. The p99 of the tracking page was 1.1 and 1.7 ms with release 1.0, and 0.8, 1,326, and 3.7 ms with release 1.7. The 1.3 seconds happened with the settings we recommend." — P49-pod-*
27. 16장: "The collector wasn't the cause, since the longest pause took 11 ms. The pod had hit its CPU limit: `cpu.stat` counted 19 throttled periods during the measurement, against none in the other four runs. We didn't find what used up the quota." — P49-pod-1.7-run2: 19 periods, longest 11.0 ms; 나머지 네 실행 0
28. 16장: "If you see a run like this, compare `nr_throttled` before and after it, and repeat the run several times before you credit or blame a release. If the throttling comes back, raise the CPU limit or profile the CPU while it happens." — 권고
29. 16장 답장: "After a garbage collection it uses about 90 of its 256 MB of heap, labels included, so there's room for more parcels." — P48c-incident-1.7(+run2): 90/93 MB

부록 A의 장 번호도 고쳤다: `AlwaysPreTouch` 15, `UseCompactObjectHeaders` 2·10, `-Xlog` 2–6·10·14·15.

## 판단이 필요한 것

- 에필로그는 넣지 않았다. 16장의 답장이 책을 닫는다.
- `manuscript_lint`의 `backmatter`가 2장 "## References and the 32 GB Line"과 4장 "## References That Let Go"에 경고를 낸다. 자바의 참조를 다루는 본문 절이라 그대로 둔다. `internal`이 찾는 "ledger"도 예제의 `HubLedger`를 가리키는 말이다.
- `factcheck_log.md`에 `미해소`가 없고, 원고에 작업 마커도 없다.
- 참고문헌은 본문이 실제로 쓴 출처만 실었다. Stack Overflow 링크 네 개는 자동 접근이 막혀(403) 페이지를 직접 열지 못했고 제목만 Stack Exchange API로 확인했다.
