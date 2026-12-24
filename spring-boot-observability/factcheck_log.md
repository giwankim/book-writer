## 03장 (라운드 1)

### ❌ 정정
- 1.7/s와 4.6/s의 차이 설명: "it includes the quiet time before our script started" → 5분 창 중 80초만 부하였다는 설명 + 367건만이면 약 1.2/s이고, 나머지 대부분은 같은 창 안에서 재시작 전에 넣은 시험 주문이라는 설명 — 근거: 1.7279 × 300 s ≈ 518건 > 367건, V13(12:33:06, 주문 130건), V05(uptime 120.698 s, 12:35:59). "대부분"은 캡처의 산술로 추론한 것. 외삽 설명은 Prometheus 공식 문서 `rate()`
- "the orders we had placed before the restart were not in the number" 뒤에 "They still counted toward the 1.7." 추가 — 위와 같은 근거
- "users reported that a service was slow" → "a report came in that an API had become slow" — Srue 원문은 제보자를 밝히지 않음
- "A small service with one real endpoint" → "two endpoints of its own" — OrderController에 POST /orders, GET /orders/{id}
- `up`이 0일 때 "check the port and the path" → "check that the service is running, then the port and the path" — V05: 서비스 중지 시 0
### ⚠️ 약화·삭제
- "The first one is frequent enough to have its own Stack Overflow question" → "The first one has its own ..." — 질문 1건은 빈도의 근거가 아님
### 🕒 신선도
- OTLP 메트릭 push 기본값 → "Spring Boot 4.2"로 명시 — 01_reference.md 4.2(L2), A6
### ✅ 확인 (요약)
- 코드·설정·PromQL·출력 블록: example/ 및 V05·V06과 일치
- Prometheus 보관 기본 15일: 공식 Storage 문서 원문(time·size 둘 다 없을 때 15d)
- "always take a rate() first, then aggregate", 카운터 리셋 자동 보정: 공식 Query functions 원문
- `_milliseconds_` 이름: 01_reference.md B2·B3의 별도 환경 관측. 본문은 책 예제의 결과라고 하지 않음
- 291개 시계열, 평균 약 13 ms, 재시작 2분 전, Srue의 90%·5초·15초: 원자료와 일치
### 미해소
- (없음)
## 06장 (라운드 1)

### ❌ 정정
- `ThreadPoolTaskExecutor receiptExecutor()` 빈 2개 → 실제로 돌린 `Executor receiptExecutor()` + `setCorePoolSize(4)`; "We tried a bean like this" → "We tried this bean" — 근거: captures/V21-own-executor.txt 끝의 코드 (실행 때는 시스템 속성으로 데코레이터만 켰다)
- 에이전트 "the setup is the same in every language" → "OpenTelemetry offers similar no-code setups for several other languages" — Java 에이전트는 JVM 전용. 근거: opentelemetry.io/docs/zero-code/ (.NET·Go·Java·JavaScript·PHP 등). [원장 오류] 01_reference.md 4.1 View B의 "the same setup in every language"
- 패치 되돌리기 안내에 전체 명령과 재빌드를 명시
- 컨테이너 오류 처리 인용 앞에 원문의 한정어 "typically" 복원
### ⚠️ 약화·삭제
- 체크리스트 3번 "It should be set ... end in `/v1/traces`" → "The property we use should be set ..." — 공통 속성은 경로가 자동으로 붙는다 (01_reference.md A6)
### `(fact check needed)` 해소
- 마지막 `Exception` 핸들러 + `ResponseEntityExceptionHandler`: 확인. Spring Framework "Error Responses" 문서("handles all Spring MVC exceptions")와 `ResponseEntityExceptionHandler` 소스의 `@ExceptionHandler` 목록(NoResourceFoundException, MethodArgumentNotValidException 등). 문장 정리, 문서 링크 추가, 미실행 표시 유지
### ✅ 확인 (요약)
- 캡처 V02(스팬 시각·부모 ID)·V10·V11·V12·V13·V14, datasources.yaml·application.yaml·tempo.yaml·ApiExceptionHandler와 일치
- 직접 인용 7건 원문 확인: Clozel(GitHub API), Boot Task Execution·Tracing, Framework Observability, OpenTelemetry Sampling·Spring Boot starter, Spring 블로그
- 기본 샘플러 parent-based-trace-id-ratio, 배치 5초, 4317/4318, Kafka 속성(미실행 표시 있음)
### 미해소
- (없음)

## 07장 (라운드 1)

### ❌ 정정
- 우아한형제들 "tracked down a memory leak in 2019" → "described in 2019 a memory leak" — 2019-05-24는 글의 날짜이고 장애는 그 전 12월 중순. 근거: 원문
### ⚠️ 약화·삭제
- "latency looks fine" → "latency has no reason to rise, because declining a card takes no longer than accepting it" — V15 캡처에 지연 시간이 없음. 바뀐 문장은 PaymentController 코드에서 나온 추론
### ✅ 확인 (요약)
- 캡처 V15·V16, OrderService·PaymentClient·cardinality.patch와 일치. 35,000 = 500 x 약 70 (계산)
- 직접 인용 6건 원문 확인: Sri Vardhan, Boot Observability, Micrometer, Cloudflare(부분 인용), Prometheus, Loki
- 11번가 사례(Boot 3.2.1, LoadBalancer 설정, 부하 테스트의 제한된 번호) 원문과 일치. `uri` 상한 100과 초과분 거부: 레퍼런스 A6, v4.2.1 `MaximumAllowableTagsMeterFilter`
### 미해소
- (없음)
## 05장 (라운드 1)

### ❌ 정정
- 손으로 쓴 평문 로그 예의 `c.e.orders.OrderService` → `com.example.orders.OrderService` — Boot 기본 패턴은 40자까지 로거 이름을 줄이지 않는다(이 이름은 31자)
- `rate(logback_events_total{level="error"}[5m])` "draws a line" → "draws errors per second, one line for each service" — job 필터가 없고 두 서비스가 모두 스크레이프된다(prometheus.yml)
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음. Promtail EOL 2026-03-02는 날짜가 본문에 있음)
### ✅ 확인 (요약)
- config.alloy 전문, loki.yaml 보존 부분, 예외 처리기 코드, 로그 레벨 명령·출력(V08), ECS 줄(V02), `| json` 필드(V07), logback_events(V09), 마지막 검색 3줄(V02): 예제·캡처와 일치
- 44 GB·$33.59·2일, DEBUG/byte[]/폴링 3~5초: kh-coding 원문
- 레벨 = 필요한 행동, 알림이 많아 장애를 놓침: gitsunmin 원문
- 92% = 치명적 장애 48건 중(전체 198건, 데이터 시스템 5종): 01_reference.md 2.4·7.1. 논문 PDF는 이번에 텍스트로 대조하지 못함
- OWASP Docker 인용문·Logging Cheat Sheet 목록, Promtail EOL, Loki 무기한 보존, ecs/gelf/logstash: 공식 문서 원문
- Loki 삭제가 실제로 일어나는 것은 보지 못했다는 본문 고지 유지
### 미해소
- (없음)
## 01장 (라운드 1)

### ❌ 정정
- "Later that day we ran a small script" → "A few minutes later we ran a small script" — V02는 12:31:23, V05는 12:35:59
- "paste in the trace ID" → "paste the trace ID ... into the TraceQL tab" — captures/trace-slow-order.png의 실제 화면
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 명령·출력 블록: V01·V02·V05와 일치. 스팬 4개 시간은 V02-trace.json과 일치(10.362/7.188/6.706/2.621 ms). 367건은 V05·V06
- 정재우 인용·30분 이상·작성 연도: velog 원문 확인
- Niedermaier: 인터뷰 28건은 arXiv 초록, "iterative, often reactive"는 research/papers.md(전문 확인본 p. 9)와 일치
- Spring 관측성 정의: 공식 문서 원문. Kalman 1963 서지: Crossref, 현대식 정의를 Kalman의 말로 인용하지 않음
- 그림 1의 방향: compose.yaml, prometheus.yml, config.alloy, 불변식 S8
### 미해소
- (없음)
## 02장 (라운드 1)

### ❌ 정정
- duksoo.dev: 글쓴이가 `/health`를 고쳤다는 서술 → 팀(개발팀)이 바꿈, "one machine" → "two machines" — 원문 "개발팀에서 ... 변경한 것", "2개 노드를 동시에 교체" [원장 오류] (research/community.md P9의 "A developer improved")
- "It is worth walking through how this happens" → 이 사례의 원인(기동 중 무거운 체크의 타임아웃)을 한 문장으로 밝히고 DB 장애 시나리오와 구분 — 원문은 DB 장애가 아니라 JVM 웜업 중 CPU 과부하
- "The `sleep` form needs Kubernetes 1.32 or later" → "on by default since Kubernetes 1.30", 1.32 미만은 Boot 문서가 `exec`를 안내 — Kubernetes feature gate PodLifecycleSleepAction(beta·기본 on 1.30, stable 1.34), Boot cloud 문서
- "the relevant part of a deployment file" → "the pod's `spec`" — 필드는 PodSpec 소속(Deployment에서는 template 아래)
- YAML 전체가 Boot 문서에서 왔다는 서술 → `preStop` 부분만 — 해당 페이지에 probe YAML 없음
- startup probe "on the same documentation pages" → Actuator Endpoints 문서로 링크 — 해당 설명은 그 페이지에만 있음
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음, 기본값은 본문이 이미 Spring Boot 4.2로 명시)
### ✅ 확인 (요약)
- 명령·출력·설정 블록: V03·V04·application.yaml과 일치
- 기본값: 노출은 health만, 접근은 shutdown·heapdump 제외 전부 허용, liveness/readiness 그룹에 외부 체크 없음, graceful shutdown 기본 on, 단계별 30s, terminationGracePeriodSeconds 30 — Boot·Kubernetes 공식 문서
- `/livez`·`/readyz` 메인 포트, SecurityFilterChain back-off 경고: Boot Endpoints 문서 원문
- 직접 인용(Boot liveness, duksoo.dev 첫 문장, 우아한형제들 2022): 원문 확인
- Kubernetes YAML은 실행하지 않았다고 본문에 명시
### 미해소
- (없음)
## 08장 (라운드 1)

### ❌ 정정
- velog(computerphilosopher) "measuring which warnings anyone reacted to and removing the rest" → "finding the warnings that people had learned to ignore, then deleting them or adjusting their thresholds" [원장 오류] (01_reference.md 3.2 K10 "by measuring which alerts anyone reacted to") — 원문: 반응률 측정은 권고이고, 실제로는 "반응률이 낮은 알림은 경험을 통해 알고 있었다", "삭제하거나 임계치를 조정"
- "A ten-second hiccup therefore wakes nobody" → "If the ratio falls back below 5% within two minutes, nobody is woken" — `for`가 보는 것은 5분 비율이 5% 위에 머무는 시간이지 장애의 길이가 아님(20초 전면 장애도 5분 창에 약 6.7%로 남음)
- 번레이트 알림이 먼저 울린 이유: 계획 S10 교훈("only because the example has minutes of history")은 틀림 [원장 오류] (02_plan.md). 재계산: 0.0144 x 3600 s / 0.62 = 84 s, 여기에 대기 2 s와 스크레이프·평가 지연. 5% 규칙은 정상 이력이 있으면 15 s / 0.62 = 24 s 뒤 초과 + `for` 120 s = 약 144 s. 짧은 이력은 32초를 설명할 뿐 순서를 설명하지 않는다. 본문의 "about a minute and a half"는 맞고, 그래도 2분 규칙보다 빠르다는 구절을 추가
### ⚠️ 약화·삭제
- "a single failure pages you" → "can page you" — 새로 생긴 시계열의 첫 1건은 `rate()`에 증가로 잡히지 않을 수 있음
- 저트래픽 조언에 "Our suggestion ..., which is not an established rule" 명시 — Workbook의 선택지는 인공 트래픽, 서비스 묶기, 제품 변경 등
- 43.2분에 "at steady traffic" 조건 추가 — SLO가 요청 비율 기준
- 17/18에 연구의 alert storm 기준(지역당 시간당 100건 초과) 추가 — research/papers.md 논문 9
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 규칙·Alertmanager·런북·promtool 블록: 예제 파일·캡처와 문자 단위 일치(생략은 `...`). 그림 1은 alerts-firing.png와 일치
- V17: 32 s(03:43:53.822Z), 166 s(03:46:07.332Z), 38.69%, 실패 비율 5.47/8.80 = 62%, 느린 성공 4,959 ms. V18: 10 s pending, 65 s firing, 321건 무응답, 빈 결과
- 계산: 43.2분(30일)·40.32분(28일), 14.4 = 720 h의 2%, 1.44%, 4% = 25명 중 1명, 2% 실패 → 번레이트 20, 43.2분, 시간당 10건 중 1건 → 100배(Workbook의 1,000x는 쓰지 않음)
- 직접 인용 원문 확인: Prometheus Alerting, SRE Workbook 5장(번레이트 정의·표 5-8·2%/1시간), 우아한형제들 2026, Huawei 논문("Instance x is abnormal", 17/18, 400만 건 이상, 6개 안티패턴)
- 10,553 → 453: velog 원문(글쓴이 집계, 2026-03-03). Alertmanager 설정 링크: 알림 채널 설정의 공식 문서로 유효
### 미해소
- (없음)
## 09장 (라운드 1)

### ❌ 정정
- 그림 1 대체 텍스트: 지연이 풀 포화 "just after" → 풀과 같은 시점(12:43:45), 오류율만 그 뒤 — dashboard-incident.png
- "62% of customers" → "62% of orders" — V17의 분모는 주문(5.47 / 8.80)
- Ghosh "severe incidents" → "high-severity incidents" — 논문 원문 표현(심각도 0~2)
- Kakao Pay "sending warm-up requests" → 기동 시(실제 트래픽 전) 가장 많이 쓰는 로직을 미리 실행 — 원문: `ApplicationRunner`가 서비스 로직을 반복 호출 [원장 오류] (web.md S11 "warm-up requests fixed it")
- Kakao Pay "The author's conclusion" → "One heading in the post" — 인용문은 글 중간의 소제목
- 풀 크기 50의 6초 가정(약 54개)이 계산임을 "by the same arithmetic"으로 명시
- 추가: 실패한 결제 뒤 원래 코드는 404, 패치 뒤에는 `PENDING` — V19-pending-orders.txt
- 추가: 패치 뒤 풀이 고갈되면 `CannotGetJdbcConnectionException`이고 현재 핸들러는 503으로 바꾸지 않음(실행하지 않았다고 명시) — Spring Framework v7.1.1 DataSourceUtils·JdbcTemplate 소스, ApiExceptionHandler
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- 타임라인·출력 블록·표·957건·p95: V17·V19·V20과 일치. 간격 1.949초, 결제 뒤 3.009 ms: V17-trace-success.json에서 계산
- 10/3 = 3.3건/초, 패치 diff, 코드 발췌, 설정 속성: example/과 일치
- trace-slow-order.png(4.96 s, 스팬 4개), 실패 트레이스 스팬 1개(2,002 ms): 일치
- Ghosh 직접 인용·22.4%: 논문 PDF 원문. Kakao Pay 30 → 50, 배포 직후에만 증가, 인용 번역: 원문
### 미해소
- (없음)
## 10장 (라운드 1)

### ❌ 정정
- Java 에이전트가 여러 언어용이라는 서술 → 에이전트는 JVM 전용, 다른 언어는 별도 도구 — 06장 판정과 같음
- Hindsight "overloaded a 544-core cluster on purpose" → 부하를 계속 올린 시험 — 논문 원문: 0~14,000 r/s, 막힌 곳은 네트워크와 Collector
- "batch listeners do not continue a trace" → "a batch listener does not continue the trace of each message" — Spring Kafka 4.2.1 소스: 배치 관측 하나가 첫 레코드의 헤더를 문맥으로 쓴다 [원장 오류] (01_reference.md 5.5)
- wide events의 정확한 집계 비판은 HN 46346796이 아니라 다른 토론의 댓글(wiseguyeh, 39531882) → 링크 분리 [원장 오류] (01_reference.md K-C)
- "Everything here was checked against 4.2.1" → 예제는 4.2.1에서 실행, 나머지는 문서로 확인
- 세 봉지 답: 트레이스 한 건의 일반화 → 그 장애의 실패 주문은 모두 결제 호출 전에 거절됨 — V17(응답은 201과 503뿐, 503은 연결 획득 실패에서만 나옴)
### ⚠️ 약화·삭제
- "We didn't run anything in this section" → 예제의 일부가 아니며 거기서 실행하지 않음 — 리서치 단계에서 otel-lgtm과 OTel 규약은 돌려 봤다 (01_reference.md 5.2)
### 🕒 신선도
- (없음)
### ✅ 확인 (요약)
- OBI 1.0.0 = 첫 안정 릴리스(현재 1.0.1), JEP 491 "nearly all cases", exemplar 플래그, 초당 1,000 트레이스, native histogram, otel-lgtm 용도: 공식 원문
- `management.observations.conventions`, `spring.reactor.context-propagation`, micrometer-java21: Boot 4.2.1·Micrometer 1.18.1 문서
- mleonhard 인용: HN API 원문. 100%/1,000 r/s, 28%/3,000 r/s: 논문 원문
- 보관 기본값(Prometheus 15일, Loki 무기한): 03·05장 판정과 같음. 957건·12:43:21·32초: V17
### 미해소
- (없음)
## 04장 (라운드 1)

### ❌ 정정
- "`error` can say `none`" → "Our failed orders were recorded with `error="none"` and `exception="none"`", 502 / SERVER_ERROR 명시 — 근거: V06-error-labels.txt
- "No order had failed yet" → "No order had failed since the service last started" — V03·V12에서 이미 실패시킨 주문이 있고, 그 뒤 서비스가 다시 시작됨(V05)
- "every order in the window" → "every order Prometheus counted in that window" — 같은 5분 창에 3초 걸린 주문(V04)이 있으나 재시작 직전이라 집계되지 않음
- 중앙값 약 12 ms에 "over the last five minutes" 추가 — 평균(누적 카운터 367건)과 집계 대상이 다름(V05·V06)
- `percentiles-histogram` 키: "meter 이름" → "(or write `all`)" 추가 — Stack Overflow 78917650 채택 답변의 javadoc
- load.sh 5: "five" → "about five orders per second" — 실제 약 4.6/s
### ⚠️ 약화·삭제
- (없음)
### 🕒 신선도
- (없음. `jvm_memory_usage_after_gc`는 본문이 이미 4.2.1 기준으로 명시)
### ✅ 확인 (요약)
- 산술: 95/5 평균 3.095 s, p50·p95·p99, 10병렬 9.6%·100병렬 63%, 두 인스턴스 예(평균 1.05 s, 실제 2 s), 4.84/367 = 약 13 ms, GC 2%
- PromQL·YAML·대시보드 쿼리 6개·70 버킷·p50/p95/p99 값: example/ 및 V05·V06과 일치
- 직접 인용(Prometheus, Gregg, Wilkie, Grafana)과 SRE 4 신호: 원문 확인. 63%는 이상화한 계산이라고 본문에 명시됨
- 전종호 글은 접속 차단(403)으로 원문 재확인 못 함. 01_reference.md 2.2로 판정, 산술은 직접 확인
- 새 dashboard-normal.png(13:05 촬영): 캡션·대체 텍스트와 일치
### 미해소
- (없음)
## 04·05장 보충 (라운드 1)
- 05장 Yuan 2014: USENIX 공식 초록에서 198건·5개 시스템 확인. 48건·92%는 01_reference.md 2.4(p. 250)로 판정
- 04장 "V04 주문은 재시작 직전이라 집계되지 않음"은 캡처 시각에서 추론한 것
