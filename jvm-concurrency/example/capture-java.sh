#!/bin/zsh
c() { ./capture.sh "$@"; }
c V01-sequential-stay-page core-java nightjar.ch01.SequentialStayPage
c V02-waiting-room core-java nightjar.ch01.WaitingRoom
c V03-last-room-forced core-java nightjar.ch02.LastRoom forced
c V04-last-room-loop core-java nightjar.ch02.LastRoom loop
c V05a-stale-flag-plain core-java nightjar.ch02.StaleFlag plain
c V05b-stale-flag-volatile core-java nightjar.ch02.StaleFlag volatile
c V06-last-room-fixed core-java nightjar.ch03.LastRoomFixed
c V07-commission-cache core-java nightjar.ch03.CommissionCache
LINES_SHOWN=3 c V08a-deadlock-opposite core-java nightjar.ch03.DeadlockDemo opposite
grep -A24 'Java-level deadlock' captures/V08a-deadlock-opposite.txt
c V08b-deadlock-ordered core-java nightjar.ch03.DeadlockDemo ordered
c V09-pool-growth core-java nightjar.ch04.PoolGrowth
c V10-executor-ok core-java nightjar.ch04.ExecutorStayPage ok
c V11-executor-birch-down core-java nightjar.ch04.ExecutorStayPage birch-down
c V12a-future-all core-java nightjar.ch05.FutureStayPage all
c V12b-future-deadline core-java nightjar.ch05.FutureStayPage deadline
c V13-future-threads core-java nightjar.ch05.FutureSurprises threads
c V14-future-cancel core-java nightjar.ch05.FutureSurprises cancel
c V15-many-waits-sleep core-java nightjar.ch06.ManyWaits sleep
c V16-many-waits-cpu core-java nightjar.ch06.ManyWaits cpu
c V17-carrier-watch core-java nightjar.ch06.CarrierWatch
c V19-supplier-overload core-java nightjar.ch07.SupplierOverload
c V20-thread-local-cache core-java nightjar.ch07.ThreadLocalCache
c V45a-stuck-lock-jdk25 core-java nightjar.ch13.StuckService lock
