# 수락 검수: Eleven Systems on a Whiteboard

<!-- 검수: 2026-12-25 · 라운드 1 · manuscript-reviewer (fresh context) -->

줄 번호는 `04_manuscript.md` 기준이다.

## 기준 판정

| ID | 기준 | 판정 | 근거 |
|----|------|------|------|
| (a) | 챕터 완비·분량 균형 | PASS | 플랜 14장 = 원고 14장. 전 장 계획 대비 +20% 이내(최대 9장 +19%). 14장 38%는 계획된 짧은 장(1,300단어). 실측 환산(공백 뺀 1,500자/쪽) 약 165쪽, 참고문헌 제외 약 160쪽으로 합의한 160-165쪽 안 |
| (b) | 미해소 마커 0건 | PASS | `manuscript_lint.py --only markers` 0건 |
| (c) | 사실 미결 해소 | PASS | 로그의 `미해소`는 전 장 "(없음)". 참고문헌 링크 121개를 원장·로그와 전수 대조: 114개 일치, 나머지 7개(UploadPartCopy, checksum, DeletingObjectVersions, Flink state, AWS health checks, RFC 9111, HyperLogLog DOI)는 공식 1차 출처이고 앞의 여섯은 팩트체크 때 추가·열람한 문서. 본문 링크와 참고문헌 목록은 양방향으로 일치. 정정 잔존 없음(Mercator 2000년 12월, 할당량 500/s, 1억 링크/일 피크, Retry-After 지터) |
| (d) | 용어·voice·변주 | PASS | 오프닝·클로징이 인접 장과 겹치지 않음, 메타 선언 오프닝 없음, 본문 em dash 0(참고문헌 제목 1건 제외). 다만 11-13장의 축약형 빈도가 다른 장과 뚜렷이 다르다 (비차단 6) |
| (e) | 상호 참조·예제 정합 | **BLOCK** | 장 번호 참조는 모두 맞는 내용을 가리킨다. SQL·Lua·Redis 블록은 `verified_snippets.md`와 로직 일치. 그러나 10장의 읽음 위치 저장이 같은 장의 수치·스키마와 모순된다 (조치 3) |
| (f) | 약속 이행 | **BLOCK** | 열한 설계와 독자 여정은 모두 다룬다. 두 곳에서 설계가 자신의 N을 지키지 못한다 (조치 1, 2) |
| (g) | 부속 자료·구조 | PASS | 콜로폰·서문·목차·부록·참고문헌 완비, 부속은 `#`, 절 없는 장 0. 에필로그는 두지 않기로 한 결정(14장 마지막 절이 대신함) |
| (h) | 연속성 | N/A | tech-book |

## 평결

BLOCK

막는 것은 세 곳이고, 모두 문단 안에서 고칠 수 있다. 계산은 전 장을 다시 했고, 아래에 적은 것 외에는 맞는다.

## 조치

| # | 기준 | 심각도 | 담당 | 위치 | 조치 |
|---|------|--------|------|------|------|
| 1 | (f) | 높음 | editor | 2장 L340 ("Lag also matters when the primary dies"), 연쇄 L177·L352·L862 | 아래 1 |
| 2 | (f) | 높음 | editor (수치 확인 fact-checker) | 10장 L2079, 관련 L1994·L2061 | 아래 2 |
| 3 | (e) | 중간 | editor (수치 확인 fact-checker) | 10장 L1945·L1954·L1996·L2043 | 아래 3 |

### 1. 동기 대기 규칙이 약속한 내구성을 주지 못한다

L340은 "we run two and wait for either"라고 한다. 확인 응답은 두 대기 서버 중 **하나**에만 있다는 뜻이다. 프라이머리가 죽었을 때 나머지 하나를 승격하면 확인한 커밋이 사라진다. 3·5·6·7·8·11·12장의 N이 모두 이 문장에 기대고 있고, L862는 바로 그 상황("promote a replica that is a second behind")을 막았다고 말한다. 면접관이 바로 찌를 자리다.

- L340에 승격 규칙을 넣는다: 두 대기 서버의 로그 위치를 비교해 더 앞선 쪽을 승격하고, 한쪽에 닿지 못하면 자동 승격하지 않는다(닿지 않는 쪽만 그 커밋을 갖고 있을 수 있다).
- 같은 문단의 비용도 책의 표와 맞지 않는다. "has it on disk"까지 기다리면 존 간 왕복 1 ms에 대기 서버의 디스크 쓰기 1 ms가 더해져 약 2 ms다(L273 지연 표). L177의 "about 1 ms", PACELC 문단의 "about 1 ms per write", L862의 "the extra millisecond"를 함께 맞춘다. N1류 지연 요구사항은 어느 장에서도 깨지지 않는다.
- 한 문장으로 처리량을 확인해 주면 좋다: 커밋은 겹쳐서 기다리므로 5,000/s 계획값은 유지되고(약 4.4 ms × 5,000 = 22개 진행 중), 줄어드는 것은 한 행 경합이다(416/s → 약 230/s, 여전히 "a few hundred").
- 제안 문안: "When the primary dies, promote whichever standby has the longer log. If only one can be reached, stop and look: the other may be the one holding the last commits."

### 2. 연결 레지스트리의 용량 계산에서 조회가 빠졌다

L2079는 재접속 쓰기 111,000/s만 세어 샤드를 넷으로 정하고, 평소에는 한 노드로 충분한 것처럼 읽힌다. 그런데 L1994에서 소유자는 메시지마다 수신자의 `conn:{user_id}`를 조회한다. 평균 수신자 5명이면 평균 116,000/s, 피크 347,000/s로(L1943의 배달 수와 같은 값), 폭풍이 없는 날에도 한 노드의 계획값 100,000/s를 넘는다. 피크에 존을 잃으면 347,000 + 111,000 = 458,000/s로 샤드 넷의 400,000/s도 넘는다. N1과 N4가 함께 걸린다.

- 두 부하를 합쳐 다시 정한다. 예: 샤드 8개면 피크 43,000/s, 존 손실 때 57,000/s. "slightly more than … one Redis node" 문장은 조회가 크기를 정한다는 말로 바꾼다.
- `gateway:{gateway_id}` 생존 확인은 게이트웨이가 150개뿐이므로 소유자가 짧게 캐시한다고 한 구절로 밝힌다. 안 그러면 조회가 두 배가 된다.
- 같은 문단에서 레지스트리 샤드를 **잃었을 때**도 한 문장 필요하다. 지금은 항목이 사라지면 연결된 사용자가 오프라인으로 취급되고 아무도 다시 등록하지 않아, 새 메시지가 재접속 때까지 도착하지 않는다. 게이트웨이가 자기 연결을 주기적으로(예: 몇 분마다) 다시 등록하거나, 샤드가 비면 즉시 다시 쓰게 한다. 8장과 12장은 자기 Redis 손실을 다루는데 10장만 비어 있다.

### 3. "change rarely"와 `last_read_seq`가 모순된다

L1945는 멤버십이 "change rarely"라서 Postgres에 둔다고 하지만, `conversation_members`의 `last_read_seq`(L1954)는 읽을 때마다 바뀐다. L1996은 몇 초 단위로 합친다고만 하고 비율을 세지 않는다. 배달 평균 116,000/s 중 다섯에 하나만 읽음 갱신이 되어도 23,000/s, 피크 약 70,000/s로 Postgres 프라이머리 여러 대가 읽음 위치만 쓰게 된다. 12장이 위치 정보를 Postgres에서 뺀 이유와 같은 논리이므로 독자가 바로 알아챈다.

- 자연스러운 조치: 읽음 위치는 소유자가 메모리에서 합치고, 메시지 클러스터에 (conversation_id, user_id) 항목으로 드문드문 쓴다. 조금 뒤처져도 해롭지 않다. L2043의 새 소유자 시작점은 하한이기만 하면 되므로 그대로 성립한다.
- L1945의 문장, L1954의 표, L1996, 필요하면 L2043을 함께 고친다. Postgres에 남기기로 하면 갱신 비율과 필요한 샤드 수를 적는다.

## 비차단 권고

### 설계·수치

1. (f) 6장 L1209 "reconciliation settles it" — 대사 표(L1263)에는 "우리는 `unknown`, 처리사 파일에는 없음" 행이 없다. 그 시도는 영원히 `unknown`이고 `one_live_attempt`가 새 시도도 막는다. 해당 일자의 파일이 마감되고도 없으면 `declined`로 닫는다는 행을 더한다. 비차단 항목 가운데 가장 먼저 고칠 만하다.
2. (e) 8장 L1597 "the ID may still sit in a million timelines" — 푸시 상한이 팔로워 100,000명이므로 최대 십만이다. 14장 L2827 "posts copied to a million timelines"도 같은 값으로 맞춘다.
3. (f) 8장 L1553 — 696,000 reads/s를 받는 글 캐시의 크기가 없다. 계획값으로 최소 7노드다. 타임라인용 40노드만 적혀 있어 같은 노드가 맡는 것처럼 읽힌다. 한 문장이면 된다.
4. (f) 12장 Estimation — 250,000 updates/s 전부로 Redis를 재지만, 뒤에서 운행 중인 기사(열에 일곱)는 공유 집합을 건너뛴다. 실제 쓰기는 약 76,000/s다. "모두 한가한 최악을 기준으로 잡는다"고 밝히면 된다.
5. (f) 2장 L340 — 대기 서버 두 대는 데이터베이스 하나가 기계 세 대라는 뜻이다. 8장의 16대는 48대가 된다. 비용을 한 구절로 말해 두면 1장의 "a stricter N4 costs us a machine"과 이어진다.

### 문체

6. (d) 11-13장이 다른 저자의 글처럼 읽힌다. 축약형이 1-10장은 장당 15-29회, 11장 1회·12장 1회·13장 2회다. 반대로 "does not / is not / cannot"류가 11장 13회·12장 14회다. 용어 표기는 축약을 허용하므로 이 세 장의 산문(인용 제외)을 1-10장 수준으로 푼다. 담당: editor.
7. (d) 시니어 답변 절의 면책 문장이 다섯 번 나온다 (L540, L1019, L1277, L2089, L2747). 1장 L213과 서문 L48이 이미 말했으니 3장에만 두고 나머지는 지워도 된다. 특히 L2089·L2747은 채움말로 읽힌다.
8. (d) "X and not Y"가 어색한 곳: L342 "moving whole logical shards and not rehashing rows", L708 "spreads requests and not connections", L730 "about 308 and not 560", L1858 "fits likes and not seats", 8장 "the number of feed servers and not of followers", 12장 "isolation and not load". "instead of"·"rather than"으로 바꾼다.
9. (d) 짧은 경구로 문단을 닫는 버릇이 3·5·6·7·9장에 몰려 있다(예: 9장 47문단 중 10문단이 여덟 단어 이하 문장으로 끝남). 장마다 두세 개를 지우면 기계적인 느낌이 준다. "That is …" 39회, "at once" 22회도 눈에 띈다.
10. (d) 7장 끝의 세 줄 표와 14장의 네 줄 표가 거의 같다. 의도된 회수지만, 14장이 "7장에서 셋을 채웠다"고 인정하면 반복으로 읽히지 않는다.

---

# 라운드 2

<!-- 검수: 2026-12-25 · 라운드 2 · manuscript-reviewer · 줄 번호는 라운드 2 원고 기준 -->

2·6·8·10장과 11-13장을 다시 읽었고, 1·3·5·7·12·14장과 부록 A는 바뀐 주장에 기대는 문단을 대조했다.

## 라운드 1 조치의 해소

| # | 조치 | 상태 | 근거 |
|---|------|------|------|
| 1 | 2장 승격 규칙·비용 | 해소 | L340-344: 옛 프라이머리에서 두 대기 서버를 먼저 끊고, 로그를 비교해 긴 쪽을 승격하며, 하나만 닿으면 자동 승격하지 않는다. 비용 2 ms는 L271·L273 표와 맞고, 1장 L177·2장 L356·5장 L866도 같다. 한 행 경합 1/(2.41+2 ms) = 227/s → "about 230" |
| 2 | 10장 레지스트리 용량 | 해소 | L2086: 347,000 + 111,000 = 458,000/s, 샤드 8개에 43,400·57,300/s. L2068 `gateway` 키 사본, L2070 샤드 손실 복구(20,800/s) 추가. 부록 A 채팅 행 일치 |
| 3 | 10장 읽음 위치 | 해소 | `read_positions`를 메시지 클러스터로 옮기고 비율(23,200·69,400/s)을 밝혔다. 엔티티 표·그림 1·새 소유자 절차가 일치하고, 추가된 `GET …/read-positions`가 "see how far others have read"를 채운다 |

## 재판정

| ID | 판정 | 근거 |
|----|------|------|
| (a) | PASS | 10장이 계획 대비 +23%로 ±20%를 조금 넘지만 라운드 1 조치로 늘어난 설명이다. 중앙값 대비 120%. 깎지 않아도 된다 |
| (b) | PASS | 마커 0건 |
| (c) | PASS | 라운드 2 로그의 `미해소` 없음. 로그 끝의 참고(읽음 위치 엔드포인트 없음)는 그 뒤 추가로 해소. 본문 링크는 모두 참고문헌에 있다. 바뀐 수치를 재계산해 일치 |
| (d) | PASS | 11-13장 축약형이 장당 25-36회로 1-10장(18-31회)과 같은 결이 됐다. 치환이 만든 비문 하나가 남았다 (비차단 1) |
| (e) | PASS | 새 모순 없음. 1·3·5·7·11·12·14장과 부록 A가 2·8·10장의 새 규칙·수치와 맞는다 |
| (f) | PASS | 동기 대기 규칙이 3-12장의 내구성 요구를 받친다. 10장의 N1·N4가 계산으로 성립한다 |
| (g) | PASS | 변동 없음 |
| (h) | N/A | tech-book |

## 평결

ACCEPT

## 비차단 권고 (빌드 전에 editor가 그대로 바꿔 넣을 것)

1. **13장 L2632 — 비문. 꼭 고친다.** "and stops there's losing clicks quietly" → "and stops there is losing clicks quietly"
2. **6장 L1193 그림 2 캡션** — 새 대사 행이 답 없이도 `declined`로 닫으므로 "only an answer … ends it"과 어긋난다. → "Figure 2. Silence is a state of its own. While we can still ask, only an answer from the processor ends it; after that, reconciliation decides."
3. **8장 L1556** — 글 캐시 문장이 끼어들어 "them"이 가리키는 말을 잃었다. "With 99% of them answered by a cache, the database sees 6,960/s." → "With 99% of the reads answered by that cache, the database sees 6,960/s."
4. **10장 L2001** — 1,000명이 동시에 열면 읽음 위치 목록도 1,000번 읽히는데, 핫 파티션 문단은 메시지 페이지만 센다. "The app fetches the positions when a user opens a conversation." → "The app fetches the positions when a user opens a conversation. An eventual read is enough, and simultaneous requests for the same list can share one read, as in Chapter 9."
5. **11장 "Why the change number is a counter in a row"** — "It'd be the wrong choice for a shared folder" → "It would be the wrong choice for a shared folder"
