# spring-boot #51463 (rechecked 2026-12-25 via GitHub API)
state: open
title: Threads are blocked with virtual threads active while waiting for a lock to load classes with JarUrlClassLoader
created: 2026-08-26T10:02:11Z  updated: 2026-12-16T00:48:26Z
labels: status: waiting-for-triage, status: feedback-provided, for: team-meeting

## wilkinsona 2026-08-26T12:18:00Z
This appears to be a duplicate of #51379. As with that issue, we cannot diagnose the problem without a reproducer or at least knowing what is holding the lock for which the other threads are waiting.

## spring-projects-issues 2026-09-02T12:19:10Z
If you would like us to look at this issue, please provide the requested information. If the information is not provided within the next 7 days this issue will be closed.


## mikee 2026-09-02T20:19:49Z
We've been able to reproduce this https://github.com/spring-projects/spring-boot/issues/51379#issuecomment-5487646441

## icikle 2026-09-03T10:50:43Z
@wilkinsona I've opened [#51552](https://github.com/spring-projects/spring-boot/pull/51552) with a fix and a test that reproduces this deadlock. 
                                                                                                                                                 
The fix I've added is simply moving the concurrency handling in NestedJarFile to use a read/write lock instead of synchronized blocks. This means that there is no risk of monitor contention with other code using synchronized. This issue is not related to virtual threads but appears to be more likely to be hit when virtual threads are in use.                                                                                                                                    

The test in my PR is an adaption of an earlier version that I used to create a thread dump to confirm I was seeing the same type of deadlock. 

## wilkinsona 2026-09-03T11:20:19Z
Thanks for taking a look, @icikle. Unfortunately, that fix [isn't suitable](https://github.com/spring-projects/spring-boot/pull/51552#issuecomment-5524774763).

> The test in my PR is an adaption of an earlier version that I used to create a thread dump to confirm I was seeing the same type of deadlock.

The test doesn't create the same type of deadlock.

Unlike the thread dump shared above, when the test hangs, its thread dump report a deadlock:

```
Found one Java-level deadlock:
=============================
"holds-external-lock-then-wants-jar-monitor":
  waiting to lock monitor 0x0000000735ae2760 (object 0x0000000a53c8f600, a org.springframework.boot.loader.jar.NestedJarFile),
  which is held by "holds-jar-monitor-then-wants-external-lock"

"holds-jar-monitor-then-wants-external-lock":
  waiting to lock monitor 0x0000000735ae24c0 (object 0x0000000a53cddb40, a java.lang.Object),
  which is held by "holds-external-lock-then-wants-jar-monitor"

Java stack information for the threads listed above:
===================================================
"holds-external-lock-then-wants-jar-monitor":
	at org.springframework.boot.loader.jar.NestedJarFile.getContentEntry(NestedJarFile.java:295)
	- waiting to lock <0x0000000a53c8f600> (a org.springframework.boot.loader.jar.NestedJarFile)
	at org.springframework.boot.loader.jar.NestedJarFile.getNestedJarEntry(NestedJarFile.java:264)
	at org.springframework.boot.loader.jar.NestedJarFile.getEntry(NestedJarFile.java:234)
	at org.springframework.boot.loader.jar.NestedJarFile.getEntry(NestedJarFile.java:1)
	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests.lambda$0(NestedJarFileLockOrderingDeadlockTests.java:65)
	- locked <0x0000000a53cddb40> (a java.lang.Object)
	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests$$Lambda$530/0x000000700112ad90.run(Unknown Source)
	at java.lang.Thread.run(java.base@17.0.18/Thread.java:840)
"holds-jar-monitor-then-wants-external-lock":
	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests.lambda$1(NestedJarFileLockOrderingDeadlockTests.java:77)
	- waiting to lock <0x0000000a53cddb40> (a java.lang.Object)
	- locked <0x0000000a53c8f600> (a org.springframework.boot.loader.jar.NestedJarFile)
	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests$$Lambda$531/0x000000700112afb8.run(Unknown Source)
	at java.lang.Thread.run(java.base@17.0.18/Thread.java:840)

Found 1 deadlock.
```


Furthermore, the same deadlock occurs when the test is changed to use `JarFile` instead of `NestedJarFile`:

```
Found one Java-level deadlock:
=============================
"holds-external-lock-then-wants-jar-monitor":
  waiting to lock monitor 0x00000007f647e060 (object 0x0000000b17c72020, a java.util.jar.JarFile),
  which is held by "holds-jar-monitor-then-wants-external-lock"

"holds-jar-monitor-then-wants-external-lock":
  waiting to lock monitor 0x00000007f647df80 (object 0x0000000b17c729b0, a java.lang.Object),
  which is held by "holds-external-lock-then-wants-jar-monitor"

Java stack information for the threads listed above:
===================================================
"holds-external-lock-then-wants-jar-monitor":
	at java.util.jar.JarFile.checkForSpecialAttributes(java.base@17.0.18/JarFile.java:1001)
	- waiting to lock <0x0000000b17c72020> (a java.util.jar.JarFile)
	at java.util.jar.JarFile.isMultiRelease(java.base@17.0.18/JarFile.java:388)
	at java.util.jar.JarFile.getEntry(java.base@17.0.18/JarFile.java:511)
	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests.lambda$0(NestedJarFileLockOrderingDeadlockTests.java:65)
	- locked <0x0000000b17c729b0> (a java.lang.Object)
	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests$$Lambda$528/0x0000007001127bc8.run(Unknown Source)
	at java.lang.Thread.run(java.base@17.0.18/Thread.java:840)
"holds-jar-monitor-then-wants-external-lock":
	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests.lambda$1(NestedJarFileLockOrderingDeadlockTests.java:77)
	- waiting to lock <0x0000000b17c729b0> (a java.lang.Object)
	- locked <0x0000000b17c72020> (a java.util.jar.JarFile)
	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests$$Lambda$529/0x0000007001122000.run(Unknown Source)
	at java.lang.Thread.run(java.base@17.0.18/Thread.java:840)

Found 1 deadlock.
```

This isn't surprising as `NestedJarFile` deliberately uses the same locking model as `JarFile`.

The situation remains that we either need a reproducer or, at a minimum, some information about what's holding the lock.

## icikle 2026-09-03T14:58:43Z
Hi

Thanks for taking the time to review and reply.

I think that the issue will only show as a deadlock in the thread dump when
real threads are being used instead of virtual threads.  Given the spring
projects current requirement to be java 17 based using virtual threads in
the test required gradle changes that I didn't think would fly for the PR.
After looking at your feedback though I did tweak gradle locally so I could
use virtual threads for the test.  The same blocking behaviour is observed
but now no deadlock is reported in the thread dump.  Attached are both a
text and json dump from the test running with virtual threads.  The virtual
threads aren't visible in the text version but do show in the json version
and are listed as blocked.  I believe this is a bit of a gap in the
detection mechanism here - we can see the virtual threads are blocked but
there is no "Found one Java-level deadlock" type message - maybe they
aren't considered Java level?

I get the reasoning for wanting a consistent locking mechanism with the
parent classes - makes sense.  I may have been too quick to reach for a
locks

I think I know how to solve this without moving to locking and will try
that in the morning but any further feedback around the dumps and test case
would be great.

I've also attached the version of the test that uses virtual threads for
your info.  For this to run the gradle tweak is :

tasks.named('compileTestJava') {
    options.release = 21
    options.compilerArgs.remove('-Werror')
}


{
  "tid": "43",
  "time": "2026-09-03T14:15:31.979977Z",
  "virtual": true,
  "name": "holds-jar-monitor-then-wants-external-lock",
  "state": "BLOCKED",
  "blockedOn": ***@***.***",
  "stack": [
    "org.springframework.boot.loader.jar.PreChangeNestedJarFileLockOrderingDeadlockVirtualThreadTests.lambda$forceContentionForLock$1(PreChangeNestedJarFileLockOrderingDeadlockVirtualThreadTests.java:72)",
    "java.base\/java.lang.VirtualThread.run(VirtualThread.java:475)"
  ],
  "monitorsOwned": [
    {
      "depth": 0,
      "locks": [
        ***@***.***"
      ]
    }
  ]
}
and

{
  "tid": "41",
  "time": "2026-09-03T14:15:31.979853Z",
  "virtual": true,
  "name": "holds-external-lock-then-wants-jar-monitor",
  "state": "BLOCKED",
  "blockedOn": ***@***.***",
  "stack": [
    "org.springframework.boot.loader.jar.NestedJarFile.hasEntry(NestedJarFile.java:252)",
    "org.springframework.boot.loader.jar.PreChangeNestedJarFileLockOrderingDeadlockVirtualThreadTests.lambda$forceContentionForLock$0(PreChangeNestedJarFileLockOrderingDeadlockVirtualThreadTests.java:59)",
    "java.base\/java.lang.VirtualThread.run(VirtualThread.java:475)"
  ],
  "monitorsOwned": [
    {
      "depth": 1,
      "locks": [
        ***@***.***"
      ]
    }
  ]
},


Regards

Ian Kettle


On Thu, Sep 3, 2026 at 11:20 PM Andy Wilkinson ***@***.***>
wrote:

> *wilkinsona* left a comment (spring-projects/spring-boot#51463)
> <https://github.com/spring-projects/spring-boot/issues/51463#issuecomment-5524919284>
>
> Thanks for taking a look, @icikle <https://github.com/icikle>.
> Unfortunately, that fix isn't suitable
> <https://github.com/spring-projects/spring-boot/pull/51552#issuecomment-5524774763>
> .
>
> The test in my PR is an adaption of an earlier version that I used to
> create a thread dump to confirm I was seeing the same type of deadlock.
>
> The test doesn't create the same type of deadlock.
>
> Unlike the thread dump shared above, when the test hangs, its thread dump
> report a deadlock:
>
> Found one Java-level deadlock:
> =============================
> "holds-external-lock-then-wants-jar-monitor":
>   waiting to lock monitor 0x0000000735ae2760 (object 0x0000000a53c8f600, a org.springframework.boot.loader.jar.NestedJarFile),
>   which is held by "holds-jar-monitor-then-wants-external-lock"
>
> "holds-jar-monitor-then-wants-external-lock":
>   waiting to lock monitor 0x0000000735ae24c0 (object 0x0000000a53cddb40, a java.lang.Object),
>   which is held by "holds-external-lock-then-wants-jar-monitor"
>
> Java stack information for the threads listed above:
> ===================================================
> "holds-external-lock-then-wants-jar-monitor":
> 	at org.springframework.boot.loader.jar.NestedJarFile.getContentEntry(NestedJarFile.java:295)
> 	- waiting to lock <0x0000000a53c8f600> (a org.springframework.boot.loader.jar.NestedJarFile)
> 	at org.springframework.boot.loader.jar.NestedJarFile.getNestedJarEntry(NestedJarFile.java:264)
> 	at org.springframework.boot.loader.jar.NestedJarFile.getEntry(NestedJarFile.java:234)
> 	at org.springframework.boot.loader.jar.NestedJarFile.getEntry(NestedJarFile.java:1)
> 	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests.lambda$0(NestedJarFileLockOrderingDeadlockTests.java:65)
> 	- locked <0x0000000a53cddb40> (a java.lang.Object)
> 	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests$$Lambda$530/0x000000700112ad90.run(Unknown Source)
> 	at ***@***.***/Thread.java:840)
> "holds-jar-monitor-then-wants-external-lock":
> 	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests.lambda$1(NestedJarFileLockOrderingDeadlockTests.java:77)
> 	- waiting to lock <0x0000000a53cddb40> (a java.lang.Object)
> 	- locked <0x0000000a53c8f600> (a org.springframework.boot.loader.jar.NestedJarFile)
> 	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests$$Lambda$531/0x000000700112afb8.run(Unknown Source)
> 	at ***@***.***/Thread.java:840)
>
> Found 1 deadlock.
>
> Furthermore, the same deadlock occurs when the test is changed to use
> JarFile instead of NestedJarFile:
>
> Found one Java-level deadlock:
> =============================
> "holds-external-lock-then-wants-jar-monitor":
>   waiting to lock monitor 0x00000007f647e060 (object 0x0000000b17c72020, a java.util.jar.JarFile),
>   which is held by "holds-jar-monitor-then-wants-external-lock"
>
> "holds-jar-monitor-then-wants-external-lock":
>   waiting to lock monitor 0x00000007f647df80 (object 0x0000000b17c729b0, a java.lang.Object),
>   which is held by "holds-external-lock-then-wants-jar-monitor"
>
> Java stack information for the threads listed above:
> ===================================================
> "holds-external-lock-then-wants-jar-monitor":
> 	at ***@***.***/JarFile.java:1001)
> 	- waiting to lock <0x0000000b17c72020> (a java.util.jar.JarFile)
> 	at ***@***.***/JarFile.java:388)
> 	at ***@***.***/JarFile.java:511)
> 	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests.lambda$0(NestedJarFileLockOrderingDeadlockTests.java:65)
> 	- locked <0x0000000b17c729b0> (a java.lang.Object)
> 	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests$$Lambda$528/0x0000007001127bc8.run(Unknown Source)
> 	at ***@***.***/Thread.java:840)
> "holds-jar-monitor-then-wants-external-lock":
> 	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests.lambda$1(NestedJarFileLockOrderingDeadlockTests.java:77)
> 	- waiting to lock <0x0000000b17c729b0> (a java.lang.Object)
> 	- locked <0x0000000b17c72020> (a java.util.jar.JarFile)
> 	at org.springframework.boot.loader.jar.NestedJarFileLockOrderingDeadlockTests$$Lambda$529/0x0000007001122000.run(Unknown Source)
> 	at ***@***.***/Thread.java:840)
>
> Found 1 deadlock.
>
> This isn't surprising as NestedJarFile deliberately uses the same locking
> model as JarFile.
>
> The situation remains that we either need a reproducer or, at a minimum,
> some information about what's holding the lock.
>
> —
> Reply to this email directly, view it on GitHub
> <https://github.com/spring-projects/spring-boot/issues/51463?email_source=notifications&email_token=AGEJQXTUCXY273ZXX4D7QV35NFHYZA5CNFSNUABFM5UWIORPF5TWS5BNNB2WEL2JONZXKZKDN5WW2ZLOOQXTKNJSGQ4TCOJSHA2KM4TFMFZW63VHNVSW45DJN5XKKZLWMVXHJLDGN5XXIZLSL5RWY2LDNM#issuecomment-5524919284>,
> or unsubscribe
> <https://github.com/notifications/unsubscribe-auth/AGEJQXRPRMRPLOTBJQ6CCOL5NFHYZAVCNFSNUABDKJSXA33TNF2G64TZHM3DEOJWG44TAO2JONZXKZJ3GUZDKNJXGU4TIMJYUF3AE>
> .
> Triage notifications, keep track of coding agent tasks and review pull
> requests on the go with GitHub Mobile for iOS
> <https://github.com/notifications/mobile/ios/AGEJQXTUSEVGK6P5LHCSU7L5NFHYZA5CNFSNUABFM5UWIORPF5TWS5BNNB2WEL2JONZXKZKDN5WW2ZLOOQXTKNJSGQ4TCOJSHA2KM4TFMFZW63VHNVSW45DJN5XKKZLWMVXHJKTGN5XXIZLSL5UW64Y>
> and Android
> <https://github.com/notifications/mobile/android/AGEJQXXYRCTOHKYGSF7WZND5NFHYZA5CNFSNUABFM5UWIORPF5TWS5BNNB2WEL2JONZXKZKDN5WW2ZLOOQXTKNJSGQ4TCOJSHA2KM4TFMFZW63VHNVSW45DJN5XKKZLWMVXHJLTGN5XXIZLSL5QW4ZDSN5UWI>.
> Download it today!
> You are receiving this because you were mentioned.Message ID:
> ***@***.***>
>

38284:
2026-09-04 02:14:50
Full thread dump OpenJDK 64-Bit Server VM (26.0.2.1 mixed mode, sharing)
                 JDK version: OpenJDK Runtime Environment Homebrew (26.0.2.1) (build 26.0.2.1)

Threads class SMR info:
_java_thread_list=0x00000008ad4afe20, length=17, elements={
0x00000001030a3790, 0x00000008acdf9000, 0x00000008acdf9800, 0x00000008acdfa000,
0x00000008acdfa800, 0x00000008acdfb000, 0x00000008acd51400, 0x00000008acd51e00,
0x00000008acdfb800, 0x00000008aceb4000, 0x00000008aae5a800, 0x00000008aceb7000,
0x00000008aae90000, 0x00000008aae91000, 0x00000008aaf5d800, 0x00000008aaf5f000,
0x00000008aaf16800
}

"Test worker" #3 [4355] prio=5 os_prio=31 cpu=434.06ms elapsed=70.26s tid=0x00000001030a3790 nid=4355 waiting on condition  [0x000000016d6be000]
   java.lang.Thread.State: WAITING (parking)
	at ***@***.***/Native Method)
	- parking to wait for  <0x0000000425100000> (a java.util.concurrent.CountDownLatch$Sync)
	at ***@***.***/LockSupport.java:223)
	at ***@***.***/AbstractQueuedSynchronizer.java:790)
	at ***@***.***/AbstractQueuedSynchronizer.java:1139)
	at ***@***.***/CountDownLatch.java:230)
	at org.springframework.boot.loader.jar.PreChangeNestedJarFileLockOrderingDeadlockVirtualThreadTests.forceContentionForLock(PreChangeNestedJarFileLockOrderingDeadlockVirtualThreadTests.java:79)
	at ***@***.***/LambdaForm$DMH)
	at ***@***.***/LambdaForm$MH)
	at ***@***.***/Invokers$Holder)
	at ***@***.***/DirectMethodHandleAccessor.java:154)
	at ***@***.***/DirectMethodHandleAccessor.java:104)
	at ***@***.***/Method.java:565)
	at org.junit.platform.commons.util.ReflectionUtils.invokeMethod(ReflectionUtils.java:701)
	at org.junit.platform.commons.support.ReflectionSupport.invokeMethod(ReflectionSupport.java:502)
	at org.junit.jupiter.engine.support.MethodReflectionUtils.invoke(MethodReflectionUtils.java:45)
	at org.junit.jupiter.engine.execution.MethodInvocation.proceed(MethodInvocation.java:61)
	at org.junit.jupiter.engine.execution.InvocationInterceptorChain$ValidatingInvocation.proceed(InvocationInterceptorChain.java:124)
	at org.junit.jupiter.engine.extension.TimeoutExtension.intercept(TimeoutExtension.java:163)
	at org.junit.jupiter.engine.extension.TimeoutExtension.interceptTestableMethod(TimeoutExtension.java:148)
	at org.junit.jupiter.engine.extension.TimeoutExtension.interceptTestMethod(TimeoutExtension.java:86)
	at org.junit.jupiter.engine.descriptor.TestMethodTestDescriptor$$Lambda/0x000001e00113e558.apply(Unknown Source)
	at org.junit.jupiter.engine.execution.InterceptingExecutableInvoker$ReflectiveInterceptorCall.lambda$ofVoidMethod$0(InterceptingExecutableInvoker.java:123)
	at org.junit.jupiter.engine.execution.InterceptingExecutableInvoker$ReflectiveInterceptorCall$$Lambda/0x000001e001179a48.apply(Unknown Source)
	at org.junit.jupiter.engine.execution.InterceptingExecutableInvoker.lambda$invoke$0(InterceptingExecutableInvoker.java:105)
	at org.junit.jupiter.engine.execution.InterceptingExecutableInvoker$$Lambda/0x000001e00117a148.apply(Unknown Source)
	at org.junit.jupiter.engine.execution.InvocationInterceptorChain$InterceptedInvocation.proceed(InvocationInterceptorChain.java:99)
	at org.junit.jupiter.engine.execution.InvocationInterceptorChain.proceed(InvocationInterceptorChain.java:66)
	at org.junit.jupiter.engine.execution.InvocationInterceptorChain.chainAndInvoke(InvocationInterceptorChain.java:47)
	at org.junit.jupiter.engine.execution.InvocationInterceptorChain.invoke(InvocationInterceptorChain.java:39)
	at org.junit.jupiter.engine.execution.InterceptingExecutableInvoker.invoke(InterceptingExecutableInvoker.java:104)
	at org.junit.jupiter.engine.execution.InterceptingExecutableInvoker.invoke(InterceptingExecutableInvoker.java:98)
	at org.junit.jupiter.engine.execution.InterceptingExecutableInvoker.invokeVoid(InterceptingExecutableInvoker.java:71)
	at org.junit.jupiter.engine.descriptor.TestMethodTestDescriptor.lambda$invokeTestMethod$0(TestMethodTestDescriptor.java:219)
	at org.junit.jupiter.engine.descriptor.TestMethodTestDescriptor$$Lambda/0x000001e0011795d0.execute(Unknown Source)
	at org.junit.platform.engine.support.hierarchical.ThrowableCollector.execute(ThrowableCollector.java:74)
	at org.junit.jupiter.engine.descriptor.TestMethodTestDescriptor.invokeTestMethod(TestMethodTestDescriptor.java:215)
	at org.junit.jupiter.engine.descriptor.TestMethodTestDescriptor.execute(TestMethodTestDescriptor.java:157)
	at org.junit.jupiter.engine.descriptor.TestMethodTestDescriptor.execute(TestMethodTestDescriptor.java:70)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.lambda$executeRecursively$2(NodeTestTask.java:176)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask$$Lambda/0x000001e00115f7b0.execute(Unknown Source)
	at org.junit.platform.engine.support.hierarchical.ThrowableCollector.execute(ThrowableCollector.java:74)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.lambda$executeRecursively$1(NodeTestTask.java:166)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask$$Lambda/0x000001e00115f580.invoke(Unknown Source)
	at org.junit.platform.engine.support.hierarchical.Node.around(Node.java:138)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.lambda$executeRecursively$0(NodeTestTask.java:164)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask$$Lambda/0x000001e00115f148.execute(Unknown Source)
	at org.junit.platform.engine.support.hierarchical.ThrowableCollector.execute(ThrowableCollector.java:74)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.executeRecursively(NodeTestTask.java:163)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.execute(NodeTestTask.java:116)
	at org.junit.platform.engine.support.hierarchical.SameThreadHierarchicalTestExecutorService$$Lambda/0x000001e001160498.accept(Unknown Source)
	at ***@***.***/ArrayList.java:1612)
	at org.junit.platform.engine.support.hierarchical.SameThreadHierarchicalTestExecutorService.invokeAll(SameThreadHierarchicalTestExecutorService.java:42)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.lambda$executeRecursively$2(NodeTestTask.java:180)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask$$Lambda/0x000001e00115f7b0.execute(Unknown Source)
	at org.junit.platform.engine.support.hierarchical.ThrowableCollector.execute(ThrowableCollector.java:74)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.lambda$executeRecursively$1(NodeTestTask.java:166)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask$$Lambda/0x000001e00115f580.invoke(Unknown Source)
	at org.junit.platform.engine.support.hierarchical.Node.around(Node.java:138)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.lambda$executeRecursively$0(NodeTestTask.java:164)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask$$Lambda/0x000001e00115f148.execute(Unknown Source)
	at org.junit.platform.engine.support.hierarchical.ThrowableCollector.execute(ThrowableCollector.java:74)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.executeRecursively(NodeTestTask.java:163)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.execute(NodeTestTask.java:116)
	at org.junit.platform.engine.support.hierarchical.SameThreadHierarchicalTestExecutorService$$Lambda/0x000001e001160498.accept(Unknown Source)
	at ***@***.***/ArrayList.java:1612)
	at org.junit.platform.engine.support.hierarchical.SameThreadHierarchicalTestExecutorService.invokeAll(SameThreadHierarchicalTestExecutorService.java:42)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.lambda$executeRecursively$2(NodeTestTask.java:180)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask$$Lambda/0x000001e00115f7b0.execute(Unknown Source)
	at org.junit.platform.engine.support.hierarchical.ThrowableCollector.execute(ThrowableCollector.java:74)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.lambda$executeRecursively$1(NodeTestTask.java:166)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask$$Lambda/0x000001e00115f580.invoke(Unknown Source)
	at org.junit.platform.engine.support.hierarchical.Node.around(Node.java:138)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.lambda$executeRecursively$0(NodeTestTask.java:164)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask$$Lambda/0x000001e00115f148.execute(Unknown Source)
	at org.junit.platform.engine.support.hierarchical.ThrowableCollector.execute(ThrowableCollector.java:74)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.executeRecursively(NodeTestTask.java:163)
	at org.junit.platform.engine.support.hierarchical.NodeTestTask.execute(NodeTestTask.java:116)
	at org.junit.platform.engine.support.hierarchical.SameThreadHierarchicalTestExecutorService.submit(SameThreadHierarchicalTestExecutorService.java:36)
	at org.junit.platform.engine.support.hierarchical.HierarchicalTestExecutor.execute(HierarchicalTestExecutor.java:52)
	at org.junit.platform.engine.support.hierarchical.HierarchicalTestEngine.execute(HierarchicalTestEngine.java:58)
	at org.junit.platform.launcher.core.EngineExecutionOrchestrator.executeEngine(EngineExecutionOrchestrator.java:246)
	at org.junit.platform.launcher.core.EngineExecutionOrchestrator.failOrExecuteEngine(EngineExecutionOrchestrator.java:218)
	at org.junit.platform.launcher.core.EngineExecutionOrchestrator.execute(EngineExecutionOrchestrator.java:179)
	at org.junit.platform.launcher.core.EngineExecutionOrchestrator.execute(EngineExecutionOrchestrator.java:108)
	at org.junit.platform.launcher.core.EngineExecutionOrchestrator.lambda$execute$0(EngineExecutionOrchestrator.java:66)
	at org.junit.platform.launcher.core.EngineExecutionOrchestrator$$Lambda/0x000001e00114e208.accept(Unknown Source)
	at org.junit.platform.launcher.core.EngineExecutionOrchestrator.withInterceptedStreams(EngineExecutionOrchestrator.java:157)
	at org.junit.platform.launcher.core.EngineExecutionOrchestrator.execute(EngineExecutionOrchestrator.java:65)
	at org.junit.platform.launcher.core.DefaultLauncher.execute(DefaultLauncher.java:125)
	at org.junit.platform.launcher.core.DefaultLauncher.execute(DefaultLauncher.java:114)
	at org.junit.platform.launcher.core.DefaultLauncher.execute(DefaultLauncher.java:93)
	at org.junit.platform.launcher.core.DelegatingLauncher.execute(DelegatingLauncher.java:48)
	at org.junit.platform.launcher.core.InterceptingLauncher.lambda$execute$0(InterceptingLauncher.java:41)
	at org.junit.platform.launcher.core.InterceptingLauncher$$Lambda/0x000001e0010bc708.proceed(Unknown Source)
	at org.junit.platform.launcher.core.ClasspathAlignmentCheckingLauncherInterceptor.intercept(ClasspathAlignmentCheckingLauncherInterceptor.java:25)
	at org.junit.platform.launcher.core.InterceptingLauncher.execute(InterceptingLauncher.java:40)
	at org.junit.platform.launcher.core.DelegatingLauncher.execute(DelegatingLauncher.java:48)
	at org.gradle.api.internal.tasks.testing.junitplatform.JUnitPlatformTestDefinitionProcessor$CollectThenExecuteTestDefinitionConsumer.processAllTestDefinitions(JUnitPlatformTestDefinitionProcessor.java:206)
	at org.gradle.api.internal.tasks.testing.junitplatform.JUnitPlatformTestDefinitionProcessor$CollectThenExecuteTestDefinitionConsumer.access$000(JUnitPlatformTestDefinitionProcessor.java:123)
	at org.gradle.api.internal.tasks.testing.junitplatform.JUnitPlatformTestDefinitionProcessor.stop(JUnitPlatformTestDefinitionProcessor.java:117)
	at org.gradle.api.internal.tasks.testing.SuiteTestDefinitionProcessor.stop(SuiteTestDefinitionProcessor.java:63)
	at ***@***.***/LambdaForm$DMH)
	at ***@***.***/LambdaForm$MH)
	at ***@***.***/Invokers$Holder)
	at ***@***.***/DirectMethodHandleAccessor.java:154)
	at ***@***.***/DirectMethodHandleAccessor.java:104)
	at ***@***.***/Method.java:565)
	at org.gradle.internal.dispatch.MethodInvocation.invokeOn(MethodInvocation.java:77)
	at org.gradle.internal.dispatch.ReflectionDispatch.dispatch(ReflectionDispatch.java:28)
	at org.gradle.internal.dispatch.ReflectionDispatch.dispatch(ReflectionDispatch.java:19)
	at org.gradle.internal.dispatch.ContextClassLoaderDispatch.dispatch(ContextClassLoaderDispatch.java:33)
	at org.gradle.internal.dispatch.ProxyDispatchAdapter$DispatchingInvocationHandler.invoke(ProxyDispatchAdapter.java:88)
	at jdk.proxy1.$Proxy4.stop(jdk.proxy1/Unknown Source)
	at org.gradle.api.internal.tasks.testing.worker.TestWorker$3.run(TestWorker.java:195)
	at org.gradle.api.internal.tasks.testing.worker.TestWorker.executeAndMaintainThreadName(TestWorker.java:126)
	at org.gradle.api.internal.tasks.testing.worker.TestWorker.execute(TestWorker.java:103)
	at org.gradle.api.internal.tasks.testing.worker.TestWorker.execute(TestWorker.java:63)
	at org.gradle.process.internal.worker.child.ActionExecutionWorker.execute(ActionExecutionWorker.java:56)
	at org.gradle.process.internal.worker.child.SystemApplicationClassLoaderWorker.call(SystemApplicationClassLoaderWorker.java:122)
	at org.gradle.process.internal.worker.child.SystemApplicationClassLoaderWorker.call(SystemApplicationClassLoaderWorker.java:72)
	at worker.org.gradle.process.internal.worker.GradleWorkerMain.run(GradleWorkerMain.java:69)
	at worker.org.gradle.process.internal.worker.GradleWorkerMain.main(GradleWorkerMain.java:74)

"Reference Handler" #15 [28931] daemon prio=10 os_prio=31 cpu=0.44ms elapsed=70.25s tid=0x00000008acdf9000 nid=28931 waiting on condition  [0x000000016ea46000]
   java.lang.Thread.State: RUNNABLE
	at ***@***.***/Native Method)
	at ***@***.***/Reference.java:240)
	at ***@***.***/Reference.java:202)

"Finalizer" #16 [24835] daemon prio=8 os_prio=31 cpu=0.04ms elapsed=70.25s tid=0x00000008acdf9800 nid=24835 in Object.wait()  [0x000000016ec52000]
   java.lang.Thread.State: WAITING (on object monitor)
	at ***@***.***/Native Method)
	- waiting on <0x00000004201413a8> (a java.lang.ref.ReferenceQueue$Lock)
	at ***@***.***/Object.java:391)
	at ***@***.***/Object.java:353)
	at ***@***.***/ReferenceQueue.java:137)
	at ***@***.***/ReferenceQueue.java:215)
	- locked <0x00000004201413a8> (a java.lang.ref.ReferenceQueue$Lock)
	at ***@***.***/Finalizer.java:165)

"Signal Dispatcher" #17 [25347] daemon prio=9 os_prio=31 cpu=0.37ms elapsed=70.25s tid=0x00000008acdfa000 nid=25347 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Service Thread" #18 [25603] daemon prio=9 os_prio=31 cpu=1.25ms elapsed=70.25s tid=0x00000008acdfa800 nid=25603 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Monitor Deflation Thread" #19 [28163] daemon prio=9 os_prio=31 cpu=3.71ms elapsed=70.25s tid=0x00000008acdfb000 nid=28163 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"C2 CompilerThread0" #20 [26115] daemon prio=9 os_prio=31 cpu=249.86ms elapsed=70.25s tid=0x00000008acd51400 nid=26115 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE
   No compile task

"C1 CompilerThread0" #23 [27395] daemon prio=9 os_prio=31 cpu=241.65ms elapsed=70.25s tid=0x00000008acd51e00 nid=27395 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE
   No compile task

"Notification Thread" #24 [26627] daemon prio=9 os_prio=31 cpu=0.03ms elapsed=70.25s tid=0x00000008acdfb800 nid=26627 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Common-Cleaner" #25 [26883] daemon prio=8 os_prio=31 cpu=0.10ms elapsed=70.25s tid=0x00000008aceb4000 nid=26883 in Object.wait()  [0x000000016faa6000]
   java.lang.Thread.State: TIMED_WAITING (on object monitor)
	at ***@***.***/Native Method)
	- waiting on <0x0000000420141480> (a java.lang.ref.ReferenceQueue$Lock)
	at ***@***.***/Object.java:391)
	at ***@***.***/ReferenceQueue.java:123)
	at ***@***.***/ReferenceQueue.java:201)
	- locked <0x0000000420141480> (a java.lang.ref.ReferenceQueue$Lock)
	at ***@***.***/CleanerImpl.java:146)
	at ***@***.***/Thread.java:1529)
	at ***@***.***/Thread.java:1516)
	at ***@***.***/InnocuousThread.java:148)

"/127.0.0.1:64150 to /127.0.0.1:64145 workers" #31 [34051] prio=5 os_prio=31 cpu=2.00ms elapsed=70.04s tid=0x00000008aae5a800 nid=34051 waiting on condition  [0x00000001708fa000]
   java.lang.Thread.State: WAITING (parking)
	at ***@***.***/Native Method)
	- parking to wait for  <0x000000042062f698> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at ***@***.***/LockSupport.java:369)
	at ***@***.***/AbstractQueuedSynchronizer.java:520)
	at ***@***.***/ForkJoinPool.java:4367)
	at ***@***.***/ForkJoinPool.java:4313)
	at ***@***.***/AbstractQueuedSynchronizer.java:1752)
	at org.gradle.internal.remote.internal.hub.queue.EndPointQueue.take(EndPointQueue.java:49)
	at org.gradle.internal.remote.internal.hub.MessageHub$Handler.run(MessageHub.java:403)
	at org.gradle.internal.concurrent.ExecutorPolicy$CatchAndRecordFailures.onExecute(ExecutorPolicy.java:65)
	at org.gradle.internal.concurrent.AbstractManagedExecutor$1.run(AbstractManagedExecutor.java:47)
	at ***@***.***/ThreadPoolExecutor.java:1090)
	at ***@***.***/ThreadPoolExecutor.java:614)
	at ***@***.***/Thread.java:1529)
	at ***@***.***/Thread.java:1516)

"InnocuousThread-1" #32 [40963] daemon prio=5 os_prio=31 cpu=0.07ms elapsed=70.04s tid=0x00000008aceb7000 nid=40963 in Object.wait()  [0x0000000170b06000]
   java.lang.Thread.State: WAITING (on object monitor)
	at ***@***.***/Native Method)
	- waiting on <0x0000000420630d88> (a java.lang.ref.ReferenceQueue$Lock)
	at ***@***.***/Object.java:391)
	at ***@***.***/Object.java:353)
	at ***@***.***/ReferenceQueue.java:137)
	at ***@***.***/ReferenceQueue.java:215)
	- locked <0x0000000420630d88> (a java.lang.ref.ReferenceQueue$Lock)
	at ***@***.***/BufferCleaner.java:212)
	at ***@***.***/Thread.java:1529)
	at ***@***.***/Thread.java:1516)
	at ***@***.***/InnocuousThread.java:148)

"/127.0.0.1:64150 to /127.0.0.1:64145 workers Thread 2" #33 [34563] prio=5 os_prio=31 cpu=1.05ms elapsed=70.03s tid=0x00000008aae90000 nid=34563 waiting on condition  [0x0000000170d12000]
   java.lang.Thread.State: WAITING (parking)
	at ***@***.***/Native Method)
	- parking to wait for  <0x00000004206324a8> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at ***@***.***/LockSupport.java:369)
	at ***@***.***/AbstractQueuedSynchronizer.java:520)
	at ***@***.***/ForkJoinPool.java:4367)
	at ***@***.***/ForkJoinPool.java:4313)
	at ***@***.***/AbstractQueuedSynchronizer.java:1752)
	at org.gradle.internal.remote.internal.hub.queue.EndPointQueue.take(EndPointQueue.java:49)
	at org.gradle.internal.remote.internal.hub.MessageHub$ConnectionDispatch.run(MessageHub.java:322)
	at org.gradle.internal.concurrent.ExecutorPolicy$CatchAndRecordFailures.onExecute(ExecutorPolicy.java:65)
	at org.gradle.internal.concurrent.AbstractManagedExecutor$1.run(AbstractManagedExecutor.java:47)
	at ***@***.***/ThreadPoolExecutor.java:1090)
	at ***@***.***/ThreadPoolExecutor.java:614)
	at ***@***.***/Thread.java:1529)
	at ***@***.***/Thread.java:1516)

"/127.0.0.1:64150 to /127.0.0.1:64145 workers Thread 3" #34 [40707] prio=5 os_prio=31 cpu=4.79ms elapsed=70.03s tid=0x00000008aae91000 nid=40707 runnable  [0x0000000170f1e000]
   java.lang.Thread.State: RUNNABLE
	at ***@***.***/Native Method)
	at ***@***.***/KQueueSelectorImpl.java:121)
	at ***@***.***/SelectorImpl.java:130)
	- locked <0x0000000420633be8> (a sun.nio.ch.Util$2)
	- locked <0x0000000420633b90> (a sun.nio.ch.KQueueSelectorImpl)
	at ***@***.***/SelectorImpl.java:147)
	at org.gradle.internal.remote.internal.inet.SocketConnection$SocketInputStream.read(SocketConnection.java:187)
	at com.esotericsoftware.kryo.io.Input.fill(Input.java:146)
	at com.esotericsoftware.kryo.io.Input.require(Input.java:178)
	at com.esotericsoftware.kryo.io.Input.readByte(Input.java:295)
	at org.gradle.internal.serialize.kryo.KryoBackedDecoder.readByte(KryoBackedDecoder.java:88)
	at org.gradle.internal.remote.internal.hub.InterHubMessageSerializer$MessageReader.read(InterHubMessageSerializer.java:64)
	at org.gradle.internal.remote.internal.hub.InterHubMessageSerializer$MessageReader.read(InterHubMessageSerializer.java:52)
	at org.gradle.internal.remote.internal.inet.SocketConnection.receive(SocketConnection.java:83)
	at org.gradle.internal.remote.internal.hub.MessageHub$ConnectionReceive.run(MessageHub.java:270)
	at org.gradle.internal.concurrent.ExecutorPolicy$CatchAndRecordFailures.onExecute(ExecutorPolicy.java:65)
	at org.gradle.internal.concurrent.AbstractManagedExecutor$1.run(AbstractManagedExecutor.java:47)
	at ***@***.***/ThreadPoolExecutor.java:1090)
	at ***@***.***/ThreadPoolExecutor.java:614)
	at ***@***.***/Thread.java:1529)
	at ***@***.***/Thread.java:1516)

"Cleaner-0" #39 [35843] daemon prio=8 os_prio=31 cpu=0.19ms elapsed=69.79s tid=0x00000008aaf5d800 nid=35843 in Object.wait()  [0x000000017195a000]
   java.lang.Thread.State: TIMED_WAITING (on object monitor)
	at ***@***.***/Native Method)
	- waiting on <0x000000042510d878> (a java.lang.ref.ReferenceQueue$Lock)
	at ***@***.***/Object.java:391)
	at ***@***.***/ReferenceQueue.java:123)
	at ***@***.***/ReferenceQueue.java:201)
	- locked <0x000000042510d878> (a java.lang.ref.ReferenceQueue$Lock)
	at ***@***.***/CleanerImpl.java:146)
	at ***@***.***/Thread.java:1529)
	at ***@***.***/Thread.java:1516)
	at ***@***.***/InnocuousThread.java:148)

"VirtualThread-unblocker" #40 [38915] daemon prio=5 os_prio=31 cpu=0.05ms elapsed=69.79s tid=0x00000008aaf5f000 nid=38915 runnable  [0x0000000171b66000]
   java.lang.Thread.State: RUNNABLE
	at ***@***.***/Native Method)
	at ***@***.***/VirtualThread.java:1548)
	at ***@***.***/Unknown Source)
	at ***@***.***/Thread.java:1529)
	at ***@***.***/Thread.java:1516)
	at ***@***.***/InnocuousThread.java:148)

"Attach Listener" #45 [38159] daemon prio=9 os_prio=31 cpu=0.99ms elapsed=0.09s tid=0x00000008aaf16800 nid=38159 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"GC Thread#7" os_prio=31 cpu=2.67ms elapsed=69.96s tid=0x00000008ad492000 nid=39171 runnable  

"GC Thread#6" os_prio=31 cpu=3.37ms elapsed=69.96s tid=0x00000008ad491c00 nid=35331 runnable  

"GC Thread#5" os_prio=31 cpu=4.05ms elapsed=69.96s tid=0x00000008ad491800 nid=39939 runnable  

"GC Thread#4" os_prio=31 cpu=2.72ms elapsed=69.96s tid=0x00000008ad491400 nid=40451 runnable  

"GC Thread#3" os_prio=31 cpu=2.67ms elapsed=70.04s tid=0x00000008ad327400 nid=41731 runnable  

"GC Thread#2" os_prio=31 cpu=2.83ms elapsed=70.04s tid=0x00000008ad327000 nid=41987 runnable  

"G1 Conc#1" os_prio=31 cpu=1.71ms elapsed=70.16s tid=0x00000008ad42cc00 nid=33283 runnable  

"GC Thread#1" os_prio=31 cpu=7.72ms elapsed=70.17s tid=0x00000008ad42c000 nid=43011 runnable  

"VM Thread" os_prio=31 cpu=4.66ms elapsed=70.26s tid=0x00000008ad069c00 nid=19203 runnable  

"VM Periodic Task Thread" os_prio=31 cpu=0.93ms elapsed=70.26s tid=0x00000008ad06a400 nid=20491 waiting on condition  

"G1 Service" os_prio=31 cpu=44.45ms elapsed=70.27s tid=0x00000008ad06c500 nid=17411 runnable  

"G1 Refinement Workers#0" os_prio=31 cpu=0.01ms elapsed=70.27s tid=0x00000008ad068800 nid=16899 runnable  

"G1 Refine Control" os_prio=31 cpu=0.01ms elapsed=70.27s tid=0x00000008ad06c000 nid=16387 runnable  

"G1 Conc#0" os_prio=31 cpu=1.52ms elapsed=70.27s tid=0x00000001030ace90 nid=13315 runnable  

"G1 Main Marker" os_prio=31 cpu=0.12ms elapsed=70.27s tid=0x00000001030ac4c0 nid=14083 runnable  

"GC Thread#0" os_prio=31 cpu=7.61ms elapsed=70.27s tid=0x00000001030ab180 nid=12547 runnable  

JNI global refs: 33, weak refs: 0



## icikle 2026-09-04T10:34:18Z
I've been investigating this issue and believe I've identified the root cause: both `NestedJarFile` and `FileDataBlock` expose their monitors via `synchronized(this)`, creating deadlock within ClassLoader internals during concurrent jar access under reflection/class-loading/resource loading scenarios.

**Proposed fix:** https://github.com/icikle/spring-boot/tree/fix/gh-51463-nested-jar-locking

**Changes:**
- **NestedJarFile:** Remove synchronized blocks from read-only methods, use atomic `ensureOpen()` validation to eliminate the need for synchronization (not just removing synchronized blocks but making them unnecessary). Keeps synchronization where state is mutated, maintaining consistency with superclass JarFile contract.
- **FileDataBlock:** Reduce scope of synchronized blocks by integrating atomic integer for reference counting (`AtomicInteger`) and double-checked locking for state transitions. Minimizes the synchronized window to state mutations only.  

Both changes eliminate or reduce exposed monitors while maintaining thread-safety through atomic operations and minimal synchronization.  

**Production validation:** 10 consecutive deployments (so far) with the fix deployed successfully so far - deadlocks eliminated, no hangs, no regressions observed.

**Some further context:**
- This isn't a virtual thread issue as such but the thread dump from a locked system is different between virtual threads and real threads and appears to be easier to hit with virtual threads.  The test case provided uses real threads by necessity as code base is JDK 17 language level. 
- The test case is pretty direct whereas the real world scenario is more complex.  I want to try and bring this closer to our own thread dump as posted by @mikee on gh-51379 (@mikee is a colleague - we are looking at same issue together).
- Post @mikee 's [post](https://github.com/spring-projects/spring-boot/issues/51379#issuecomment-5487646441) we upgraded to spring boot 4.1.1 to verify that the upgrade didn't fix.
- Using real threads the test case shows a deadlock
- Using virtual threads no deadlock is observed in the textual thread dump but the json thread dump shows the blocked virtual threads and what they are waiting on.  This is consistent with the initial bug reports - no deadlock shown.
- We have only observed the issue when we run with the PropertiesLauncher.  When a project using our software needs to include its own jar files with either java or configuration files we need to use the properties launcher with the `-Dloader.path` option.
- In development or environments where all resources are in the fat jar we use the JarLauncher and do not see this issue.  
- There is more detail in the test case javadocs.
- Once the deadlock relating to the NestedJarFile was sorted with the NestedJarFile fix, the deployment to a container immediately hit the issue with FileDataBlock.  It may be better to separate that from this PR but for my case the FileDataBlock fix is also needed.
- I am also looking at how our application can be contributing to the issue but as we are not the only ones hitting it do believe a low level fix would be preferable. Also the fact that the issue only shows with the PropertiesLauncher points to that being at least contributing to the issue.
- If this is isolated to the PropertiesLauncher then this bug would only effect a comparatively small subset of users. I don't have real numbers but the estimates I've seen are ~5% of users use PropertiesLauncher.
- While both launchers use the NestedJarFile the PropertiesLauncher uses it in a more dynamic and less predictable way as it discovers jars at runtime rather than via Jar metadata.
- @nalisch can you confirm if you are using PropertiesLauncher?  I couldn't tell for sure from the thread dump.

The thread dumps from the test with virtual threads enabled are below and I believe are similar the issue as reported :
[vthread-jcmd-threaddump.json](https://github.com/user-attachments/files/31830984/vthread-jcmd-threaddump.json) - shows the virtual threads blocked on NestedJarFile
[vthread-jcmd-threaddump.txt](https://github.com/user-attachments/files/31830985/vthread-jcmd-threaddump.txt) - Doesn't feature the NestedJarFile as the virtual threads are unmounted.

@wilkinsona I would appreciate feedback on the approach before opening the PR.  

## wilkinsona 2026-09-04T10:59:37Z
Thanks very much, @icikle. I'll need some time to digest things fully. In the meantime, on first read through of https://github.com/icikle/spring-boot/commit/fd623200e470b4497ca08bb8536635f6458fad98, I don't understand the change to `FileDataBlock.FileAccess`. As far as I can tell, its lock is entirely internal and it makes no use of `synchronized (this)`. Have I missed something while reviewing the diff?

## icikle 2026-09-04T12:06:38Z
@wilkinsona  I created a draft PR and there are a couple of inline comments I added including regarding the FileDataBlock.FileAccess#ensureOpen . You are right that this isn't the same type of issue with exposed monitor as the NestedJarFile one. Draft PR is at https://github.com/spring-projects/spring-boot/pull/51580/changes#r3933744372 - I will find or reproduce thread dump that lead me there tomorrow  (is late here - actually technically its tomorrow already)

## icikle 2026-09-05T03:28:25Z
@wilkinsona Here is the thread dump pointing to a blocked FileDataBlock.  There is definetly some stuff in my own companies code base here that I'm going to revisit the concurrency handling for too.  FingerPrintHolder is a synchonised method and looking at its implementation its probably not helping.  But in saying that we are still in the case where this is only something that is happening when we switch to the PropertiesLauncher and the NestedJarFile gets hit hard - the fingerprint processing its doing here is scanning for matching resources and reading a lot of files.  

Looking at this  I'm not sure if I should include the FileDataBlock.FileAccess change in my PR for this issue or create a separate issue.  The change there does remove unnecessary monitor usage and should improve performance but maybe this should be treated separately.    Any guidance here appreciated.

Interesting additional stuff in the below thread dump.
* We see one standard thread and one virtual thread (tid 3 is standard, tid 56 is virtual)
* As @mikee mentioned here - https://github.com/spring-projects/spring-boot/issues/51379#issuecomment-5487646441 we have been suspecting the health checks and prometheus scrapping on startup may be contributing to the issue. TID 56 is specifically the actuator health endpoint.  I'm going to dig further into the specific Elastic one mentioned there. 
* Seeing that thread tid 56 is RUNNABLE but doesn't seem to be responding I took a second thread dump since I still had the process running.  If it was genuinely running it should have progressed but the second thread dump showed it as still being in the same state.  The time on the second thread dump was "time": "2026-09-05T03:21:21.677109345Z" - so roughly 2 hours after I took the initial dump and the thread hadn't moved.

"threads": [
          {
            "tid": "3",
            "time": "2026-09-05T01:35:41.507528459Z",
            "name": "main",
            "state": "BLOCKED",
            "blockedOn": "java.lang.Object@3add6a78",
            "stack": [
              "org.springframework.boot.loader.zip.FileDataBlock$FileAccess.ensureOpen(FileDataBlock.java:282)",
              "org.springframework.boot.loader.zip.FileDataBlock.ensureOpen(FileDataBlock.java:117)",
              "org.springframework.boot.loader.zip.FileDataBlock.read(FileDataBlock.java:73)",
              "org.springframework.boot.loader.jar.NestedJarFile$JarEntryInputStream.read(NestedJarFile.java:728)",
              "java.base\/java.util.zip.InflaterInputStream.fill(Unknown Source)",
              "org.springframework.boot.loader.jar.ZipInflaterInputStream.fill(ZipInflaterInputStream.java:67)",
              "java.base\/java.util.zip.InflaterInputStream.read(Unknown Source)",
              "org.springframework.boot.loader.jar.ZipInflaterInputStream.read(ZipInflaterInputStream.java:57)",
              "org.springframework.boot.loader.net.protocol.jar.LazyDelegatingInputStream.read(LazyDelegatingInputStream.java:43)",
              "com.my.proj.vfs.impl.AbstractVfs.getFingerPrint(AbstractVfs.java:133)",
              "com.my.proj.vfs.impl.AbstractVfs.getFingerPrint(AbstractVfs.java:118)",
              "com.my.proj.vfs.impl.FingerPrintHolder.getFingerPrint(FingerPrintHolder.java:35)",
              "com.my.proj.vfs.impl.SpringVfsResource.getFingerPrint(SpringVfsResource.java:148)",
              "com.my.proj.impl.IncrementImpl$Data$1.call(IncrementImpl.java:272)",
              "com.my.proj.impl.IncrementImpl$Data$1.call(IncrementImpl.java:267)",
              "com.my.proj.lazy.impl.VolatileLazyValue.get(VolatileLazyValue.java:39)",
              "com.my.proj.impl.IncrementImpl.getFingerPrint(IncrementImpl.java:2142)",
              "com.my.proj.context.impl.ApplicationContextManagerImpl.startup(ApplicationContextManagerImpl.java:675)",
              "com.my.proj.spring.MainExecutor.main(MainExecutor.java:249)",
              "com.my.proj.StratusApplication.main(StratusApplication.java:98)",
              "java.base\/jdk.internal.reflect.DirectMethodHandleAccessor.invoke(Unknown Source)",
              "java.base\/java.lang.reflect.Method.invoke(Unknown Source)",
              "org.springframework.boot.loader.launch.Launcher.launch(Launcher.java:106)",
              "org.springframework.boot.loader.launch.Launcher.launch(Launcher.java:64)",
              "org.springframework.boot.loader.launch.PropertiesLauncher.main(PropertiesLauncher.java:577)"
            ],

{
            "tid": "56",
            "time": "2026-09-05T01:35:41.515462251Z",
            "virtual": true,
            "name": "tomcat-handler-2",
            "state": "RUNNABLE",
            "stack": [
              "org.springframework.boot.loader.zip.FileDataBlock$FileAccess.ensureOpen(FileDataBlock.java:282)",
              "org.springframework.boot.loader.zip.FileDataBlock.ensureOpen(FileDataBlock.java:117)",
              "org.springframework.boot.loader.zip.FileDataBlock.read(FileDataBlock.java:73)",
              "org.springframework.boot.loader.jar.NestedJarFile$JarEntryInputStream.read(NestedJarFile.java:728)",
              "java.base\/java.util.zip.InflaterInputStream.fill(Unknown Source)",
              "org.springframework.boot.loader.jar.ZipInflaterInputStream.fill(ZipInflaterInputStream.java:67)",
              "java.base\/java.util.zip.InflaterInputStream.read(Unknown Source)",
              "org.springframework.boot.loader.jar.ZipInflaterInputStream.read(ZipInflaterInputStream.java:57)",
              "org.springframework.boot.loader.net.protocol.jar.LazyDelegatingInputStream.read(LazyDelegatingInputStream.java:43)",
              "java.base\/sun.nio.cs.StreamDecoder.readBytes(Unknown Source)",
              "java.base\/sun.nio.cs.StreamDecoder.implRead(Unknown Source)",
              "java.base\/sun.nio.cs.StreamDecoder.read(Unknown Source)",
              "java.base\/java.io.InputStreamReader.read(Unknown Source)",
              "java.base\/java.io.BufferedReader.fill(Unknown Source)",
              "java.base\/java.io.BufferedReader.readLine(Unknown Source)",
              "java.base\/java.io.BufferedReader.readLine(Unknown Source)",
              "java.base\/java.util.ServiceLoader$LazyClassPathLookupIterator.parseLine(Unknown Source)",
              "java.base\/java.util.ServiceLoader$LazyClassPathLookupIterator.parse(Unknown Source)",
              "java.base\/java.util.ServiceLoader$LazyClassPathLookupIterator.nextProviderClass(Unknown Source)",
              "java.base\/java.util.ServiceLoader$LazyClassPathLookupIterator.hasNextService(Unknown Source)",
              "java.base\/java.util.ServiceLoader$LazyClassPathLookupIterator.hasNext(Unknown Source)",
              "java.base\/java.util.ServiceLoader$1.hasNext(Unknown Source)",
              "java.base\/java.util.ServiceLoader$2.hasNext(Unknown Source)",
              "java.xml\/javax.xml.stream.FactoryFinder.findServiceProvider(Unknown Source)",
              "java.xml\/javax.xml.stream.FactoryFinder.find(Unknown Source)",
              "java.xml\/javax.xml.stream.XMLOutputFactory.newFactory(Unknown Source)",
              "tools.jackson.dataformat.xml.XmlFactoryBuilder.defaultXmlOutputFactory(XmlFactoryBuilder.java:144)",
              "tools.jackson.dataformat.xml.XmlFactory.<init>(XmlFactory.java:112)",
              "tools.jackson.dataformat.xml.XmlFactory.<init>(XmlFactory.java:93)",
              "tools.jackson.dataformat.xml.XmlFactory.<init>(XmlFactory.java:89)",
              "org.springframework.http.converter.xml.JacksonXmlHttpMessageConverter.defensiveXmlFactory(JacksonXmlHttpMessageConverter.java:100)",
              "org.springframework.http.converter.xml.JacksonXmlHttpMessageConverter.<init>(JacksonXmlHttpMessageConverter.java:72)",
              "org.springframework.http.converter.DefaultHttpMessageConverters$DefaultBuilder.detectMessageConverters(DefaultHttpMessageConverters.java:319)",
              "org.springframework.http.converter.DefaultHttpMessageConverters$DefaultClientBuilder.build(DefaultHttpMessageConverters.java:468)",
              "org.springframework.web.client.DefaultRestClientBuilder.initMessageConverters(DefaultRestClientBuilder.java:508)",
              "org.springframework.web.client.DefaultRestClientBuilder.build(DefaultRestClientBuilder.java:433)",
              "com.my.proj.spring.ElasticConfig$ElasticHealth.health(ElasticConfig.java:190)",
              "org.springframework.boot.health.contributor.HealthIndicator.health(HealthIndicator.java:37)",
              "org.springframework.boot.health.actuate.endpoint.Contributor$Blocking.getDescriptor(Contributor.java:148)",
              "org.springframework.boot.health.actuate.endpoint.Contributor$Blocking.getDescriptor(Contributor.java:126)",
              "org.springframework.boot.health.actuate.endpoint.HealthEndpointSupport.getDescriptorAndLogIfSlow(HealthEndpointSupport.java:172)",
              "org.springframework.boot.health.actuate.endpoint.HealthEndpointSupport.getDescriptor(HealthEndpointSupport.java:145)",
              "org.springframework.boot.health.actuate.endpoint.HealthEndpointSupport.getAggregateDescriptor(HealthEndpointSupport.java:157)",
              "org.springframework.boot.health.actuate.endpoint.HealthEndpointSupport.getDescriptor(HealthEndpointSupport.java:141)",
              "org.springframework.boot.health.actuate.endpoint.HealthEndpointSupport.getResult(HealthEndpointSupport.java:110)",
              "org.springframework.boot.health.actuate.endpoint.HealthEndpointSupport.getResult(HealthEndpointSupport.java:80)",
              "org.springframework.boot.health.actuate.endpoint.HealthEndpointWebExtension.health(HealthEndpointWebExtension.java:85)",
              "org.springframework.boot.health.actuate.endpoint.HealthEndpointWebExtension.health(HealthEndpointWebExtension.java:79)",
              "java.base\/jdk.internal.reflect.DirectMethodHandleAccessor.invoke(Unknown Source)",
              "java.base\/java.lang.reflect.Method.invoke(Unknown Source)",
         

## icikle 2026-09-05T08:39:56Z
More detail: I took the FileDataBlock.FileAccess change out locally and made a couple of changes to my company's code. I changed the FingerPrintHolder in the above trace to use a read-write lock, which was appropriate in this case. I also found another piece of code calling getURI() on a resource as part of a toString() used in some OTel tracing (sigh) — tracing through it showed that the getURI() call alone ends up at FileDataBlock.FileAccess#ensureOpen. I removed this, since a trace shouldn't be doing something that triggers additional processing.                                                                            
                                                                                                                                                                   
After these changes, I found I could run with only the NestedJarFile change.                                                                                     
                                                                                                                                                                   
I thought maybe now I could run with spring-boot-loader 4.1.1, but unfortunately that's not the case — 4.1.1 still gives me the original issue.                  
                                                                                                                                                                   
So I think the FileDataBlock change shouldn't be included in this fix. I still see the change to FileDataBlock as a valid improvement though, and would like to follow up separately on how to get that in. 

## icikle 2026-09-05T23:50:52Z
I reverted my original change to FileDataBlock then incidentally found a latent issue in the existing code where there were 2 synchronized blocks in the read and the state can change between the 2 blocks - the concurrency tests I added (ai generated test)  to check my NestedJarFile changes were solid hit this.  I have added a different change to the FileDataBlock to close this gap and in doing so think my original change would be redundant (and overkill)

## icikle 2026-09-08T06:08:16Z
@wilkinsona I've moved my [PR](https://github.com/spring-projects/spring-boot/pull/51580) from draft to open.  

These changes either reduce the amount of synchronisation or make it more precise and maintain (or improve) the current level of concurrency handling. The reductions mean less contention for monitors and less possibility of deadlock; the NestedJarFileResources change instead moves the clearing of the cache field inside the synchronized block to fix a latent bug found in running concurrency tests and confirmed as present in the existing codebase.

## icikle 2026-09-14T09:39:00Z
I've put an application that replicates the issue at https://github.com/icikle/springboot-nestedjarfile-proof/tree/main/springboot-proof and have evolved https://github.com/spring-projects/spring-boot/pull/51580 to try and ensure that the change isn't changing more beheviour than necessary

## wilkinsona 2026-09-15T17:22:30Z
@icikle, I just wanted to say thanks for the repro. Not much progress yet as I haven't had much time with it but I have reproduced the hang so I'm now in a position to start trying to figure out what's holding the lock on the UrlNestedJarFile that the other threads are waiting for.

## icikle 2026-09-16T06:31:01Z
@wilkinsona I've had a little time to poke more at this and on top of my [existing PR](https://github.com/spring-projects/spring-boot/pull/51580) I've created a draft PR - https://github.com/icikle/spring-boot/pull/1 - showing an approach.  While my [open PR](https://github.com/spring-projects/spring-boot/pull/51580) removes hasEntry as a blocking point this draft PR takes it further with additional changes to the JarEntriesEnumeration#nextEntry and using a StampedLock in FileDataBlock.FileAccess.  These changes still need further validation but do allow the proof application to start up 66% of the time.  The only remaining lock I see in this area with this PR's changes are on NestedJarFile.getInputStream and I only see on - I've added a thread dump to the draft PR comments

## wilkinsona 2026-09-16T07:56:43Z
Comparing the locking of `NestedJarFile` and `JarFile`, both synchronise on `this` in regularly called code paths. This suggests that the problem should also occur without using Spring Boot's loader but does not explain why it has only been seen, thus far, when using a Spring Boot uber jar.

When packaged as a Spring Boot uber jar, all of an application's classes and resources are loaded from within a single outer jar. With the locking models being similar, this suggests that the problem may also occur if the application is packaged in a single "normal" jar without any nesting. I tested this theory using a [shadowed jar](https://gradleup.com/shadow/) and reproduced the hang. This is the shadow jar configuration that I used:

```kotlin
tasks.withType<ShadowJar> {
	duplicatesStrategy = DuplicatesStrategy.INCLUDE
	mergeServiceFiles()
	append("META-INF/spring.handlers")
	append("META-INF/spring.schemas")
	append("META-INF/spring.tooling")
	append("META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports")
	transform<PropertiesFileTransformer> {
		paths = listOf("META-INF/spring.factories")
	}
	manifest {
		attributes["Main-Class"] = "com.github.icikle.nestedjarfile_reproduce.NestedjarfileReproduceApplication"
	}
}
```

I launched the app with this command:

```
java -XX:ActiveProcessorCount=2 -jar build/libs/nestedjarfile-reproduce-0.0.1-SNAPSHOT-all.jar
```

An immediate hang doesn't occur as frequently, but when it does it looks very similar to the hang when using Boot's loader:

```
  .   ____          _            __ _ _
 /\\ / ___'_ __ _ _(_)_ __  __ _ \ \ \ \
( ( )\___ | '_ | '_| | '_ \/ _` | \ \ \ \
 \\/  ___)| |_)| | | | | || (_| |  ) ) ) )
  '  |____| .__|_| |_|_| |_\__, | / / / /
 =========|_|==============|___/=/_/_/_/

 :: Spring Boot ::                (v4.1.1)
```

<details>
<summary>First thread dump</summary>

```
2026-09-16 08:15:43
Full thread dump OpenJDK 64-Bit Server VM (25.0.4.1+1-LTS mixed mode, sharing):

Threads class SMR info:
_java_thread_list=0x000000072831c7c0, length=14, elements={
0x000000010486c5e0, 0x0000000726d34000, 0x0000000726d34800, 0x0000000726d35000,
0x0000000726d35800, 0x0000000726d36000, 0x0000000726c9a800, 0x0000000726c9b200,
0x0000000726d36800, 0x0000000726d37000, 0x0000000726887000, 0x0000000726fd4000,
0x0000000726fd7000, 0x0000000726fd6000
}

"main" #3 [8707] prio=5 os_prio=31 cpu=163.51ms elapsed=14.35s tid=0x000000010486c5e0 nid=8707 waiting for monitor entry  [0x000000016bf9d000]
   java.lang.Thread.State: BLOCKED (on object monitor)
	at java.util.jar.JarFile.ensureInitialization(java.base@25.0.4.1/JarFile.java:1042)
	- waiting to lock <0x0000000bdb000810> (a java.util.jar.JarFile)
	at java.util.jar.JavaUtilJarAccessImpl.ensureInitialization(java.base@25.0.4.1/JavaUtilJarAccessImpl.java:42)
	at jdk.internal.loader.URLClassPath$JarLoader$1.getManifest(java.base@25.0.4.1/URLClassPath.java:720)
	at jdk.internal.loader.BuiltinClassLoader.defineClass(java.base@25.0.4.1/BuiltinClassLoader.java:762)
	at jdk.internal.loader.BuiltinClassLoader.findClassOnClassPathOrNull(java.base@25.0.4.1/BuiltinClassLoader.java:691)
	at jdk.internal.loader.BuiltinClassLoader.loadClassOrNull(java.base@25.0.4.1/BuiltinClassLoader.java:620)
	- locked <0x0000000bdb481420> (a java.lang.Object)
	at jdk.internal.loader.BuiltinClassLoader.loadClass(java.base@25.0.4.1/BuiltinClassLoader.java:578)
	at java.lang.ClassLoader.loadClass(java.base@25.0.4.1/ClassLoader.java:490)
	at org.springframework.core.convert.support.GenericConversionService.convert(GenericConversionService.java:181)
	at org.springframework.core.convert.support.GenericConversionService.convert(GenericConversionService.java:165)
	at org.springframework.core.env.AbstractPropertyResolver.convertValueIfNecessary(AbstractPropertyResolver.java:311)
	at org.springframework.boot.context.properties.source.ConfigurationPropertySourcesPropertyResolver.getProperty(ConfigurationPropertySourcesPropertyResolver.java:86)
	at org.springframework.boot.context.properties.source.ConfigurationPropertySourcesPropertyResolver.getProperty(ConfigurationPropertySourcesPropertyResolver.java:64)
	at org.springframework.core.env.AbstractEnvironment.getProperty(AbstractEnvironment.java:552)
	at org.springframework.boot.StartupInfoLogger.lambda$appendPid$0(StartupInfoLogger.java:118)
	at org.springframework.boot.StartupInfoLogger$$Lambda/0x00000200011937c0.call(Unknown Source)
	at org.springframework.boot.StartupInfoLogger.callIfPossible(StartupInfoLogger.java:159)
	at org.springframework.boot.StartupInfoLogger.append(StartupInfoLogger.java:145)
	at org.springframework.boot.StartupInfoLogger.append(StartupInfoLogger.java:141)
	at org.springframework.boot.StartupInfoLogger.appendPid(StartupInfoLogger.java:118)
	at org.springframework.boot.StartupInfoLogger.getStartingMessage(StartupInfoLogger.java:71)
	at org.springframework.boot.StartupInfoLogger$$Lambda/0x0000020001191468.get(Unknown Source)
	at org.springframework.core.log.LogMessage$SupplierMessage.buildString(LogMessage.java:161)
	at org.springframework.core.log.LogMessage.toString(LogMessage.java:71)
	at java.lang.String.valueOf(java.base@25.0.4.1/String.java:4530)
	at org.apache.commons.logging.impl.Slf4jLogFactory$Slf4jLocationAwareLog.log(Slf4jLogFactory.java:126)
	at org.apache.commons.logging.impl.Slf4jLogFactory$Slf4jLocationAwareLog.info(Slf4jLogFactory.java:87)
	at org.springframework.boot.StartupInfoLogger.logStarting(StartupInfoLogger.java:54)
	at org.springframework.boot.SpringApplication.logStartupInfo(SpringApplication.java:636)
	at org.springframework.boot.SpringApplication.prepareContext(SpringApplication.java:397)
	at org.springframework.boot.SpringApplication.run(SpringApplication.java:320)
	at com.github.icikle.nestedjarfile_reproduce.NestedjarfileReproduceApplication.main(NestedjarfileReproduceApplication.java:33)

"Reference Handler" #12 [25603] daemon prio=10 os_prio=31 cpu=0.20ms elapsed=14.33s tid=0x0000000726d34000 nid=25603 waiting on condition  [0x000000016d116000]
   java.lang.Thread.State: RUNNABLE
	at java.lang.ref.Reference.waitForReferencePendingList(java.base@25.0.4.1/Native Method)
	at java.lang.ref.Reference.processPendingReferences(java.base@25.0.4.1/Reference.java:246)
	at java.lang.ref.Reference$ReferenceHandler.run(java.base@25.0.4.1/Reference.java:208)

"Finalizer" #13 [26115] daemon prio=8 os_prio=31 cpu=0.05ms elapsed=14.33s tid=0x0000000726d34800 nid=26115 in Object.wait()  [0x000000016d322000]
   java.lang.Thread.State: WAITING (on object monitor)
	at java.lang.Object.wait0(java.base@25.0.4.1/Native Method)
	- waiting on <0x0000000bdb0000e8> (a java.lang.ref.ReferenceQueue$Lock)
	at java.lang.Object.wait(java.base@25.0.4.1/Object.java:389)
	at java.lang.Object.wait(java.base@25.0.4.1/Object.java:351)
	at java.lang.ref.ReferenceQueue.remove0(java.base@25.0.4.1/ReferenceQueue.java:137)
	at java.lang.ref.ReferenceQueue.remove(java.base@25.0.4.1/ReferenceQueue.java:215)
	- locked <0x0000000bdb0000e8> (a java.lang.ref.ReferenceQueue$Lock)
	at java.lang.ref.Finalizer$FinalizerThread.run(java.base@25.0.4.1/Finalizer.java:165)

"Signal Dispatcher" #14 [26371] daemon prio=9 os_prio=31 cpu=0.05ms elapsed=14.33s tid=0x0000000726d35000 nid=26371 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Service Thread" #15 [26883] daemon prio=9 os_prio=31 cpu=0.17ms elapsed=14.33s tid=0x0000000726d35800 nid=26883 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Monitor Deflation Thread" #16 [27395] daemon prio=9 os_prio=31 cpu=0.41ms elapsed=14.33s tid=0x0000000726d36000 nid=27395 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"C2 CompilerThread0" #17 [27651] daemon prio=9 os_prio=31 cpu=491.80ms elapsed=14.33s tid=0x0000000726c9a800 nid=27651 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE
   No compile task

"C1 CompilerThread0" #18 [27907] daemon prio=9 os_prio=31 cpu=157.41ms elapsed=14.33s tid=0x0000000726c9b200 nid=27907 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE
   No compile task

"Notification Thread" #19 [28931] daemon prio=9 os_prio=31 cpu=0.03ms elapsed=14.33s tid=0x0000000726d36800 nid=28931 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Common-Cleaner" #20 [28163] daemon prio=8 os_prio=31 cpu=0.04ms elapsed=14.33s tid=0x0000000726d37000 nid=28163 in Object.wait()  [0x000000016e176000]
   java.lang.Thread.State: TIMED_WAITING (on object monitor)
	at java.lang.Object.wait0(java.base@25.0.4.1/Native Method)
	- waiting on <0x0000000bdb0001a0> (a java.lang.ref.ReferenceQueue$Lock)
	at java.lang.Object.wait(java.base@25.0.4.1/Object.java:389)
	at java.lang.ref.ReferenceQueue.remove0(java.base@25.0.4.1/ReferenceQueue.java:123)
	at java.lang.ref.ReferenceQueue.remove(java.base@25.0.4.1/ReferenceQueue.java:201)
	- locked <0x0000000bdb0001a0> (a java.lang.ref.ReferenceQueue$Lock)
	at jdk.internal.ref.CleanerImpl.run(java.base@25.0.4.1/CleanerImpl.java:146)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)
	at jdk.internal.misc.InnocuousThread.run(java.base@25.0.4.1/InnocuousThread.java:148)

"VirtualThread-unblocker" #23 [42499] daemon prio=5 os_prio=31 cpu=0.14ms elapsed=14.18s tid=0x0000000726887000 nid=42499 runnable  [0x000000016e79a000]
   java.lang.Thread.State: RUNNABLE
	at java.lang.VirtualThread.takeVirtualThreadListToUnblock(java.base@25.0.4.1/Native Method)
	at java.lang.VirtualThread.unblockVirtualThreads(java.base@25.0.4.1/VirtualThread.java:1519)
	at java.lang.VirtualThread$$Lambda/0x0000020001142df8.run(java.base@25.0.4.1/Unknown Source)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)
	at jdk.internal.misc.InnocuousThread.run(java.base@25.0.4.1/InnocuousThread.java:148)

"ForkJoinPool-1-worker-1" #25 [33283] daemon prio=5 os_prio=31 cpu=14118.51ms elapsed=14.18s tid=0x0000000726fd4000  [0x000000016e9a5000]
   Carrying virtual thread #29
	at jdk.internal.vm.Continuation.run(java.base@25.0.4.1/Continuation.java:251)
	at java.lang.VirtualThread.runContinuation(java.base@25.0.4.1/VirtualThread.java:297)
	at java.lang.VirtualThread$$Lambda/0x0000020001143710.run(java.base@25.0.4.1/Unknown Source)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1753)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1745)
	at java.util.concurrent.ForkJoinTask$InterruptibleTask.exec(java.base@25.0.4.1/ForkJoinTask.java:1662)
	at java.util.concurrent.ForkJoinTask.doExec(java.base@25.0.4.1/ForkJoinTask.java:511)
	at java.util.concurrent.ForkJoinPool$WorkQueue.topLevelExec(java.base@25.0.4.1/ForkJoinPool.java:1450)
	at java.util.concurrent.ForkJoinPool.runWorker(java.base@25.0.4.1/ForkJoinPool.java:2019)
	at java.util.concurrent.ForkJoinWorkerThread.run(java.base@25.0.4.1/ForkJoinWorkerThread.java:187)
   Mounted virtual thread #29
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.busySpin(NestedJarFileContentionInitializer.java:113)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$scan$0(NestedJarFileContentionInitializer.java:104)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x00000200011bf510.accept(Unknown Source)
	at java.util.stream.ForEachOps$ForEachOp$OfRef.accept(java.base@25.0.4.1/ForEachOps.java:186)
	at java.util.stream.ReferencePipeline$2$1.accept(java.base@25.0.4.1/ReferencePipeline.java:197)
	at java.util.Spliterators$ArraySpliterator.forEachRemaining(java.base@25.0.4.1/Spliterators.java:1024)
	at java.util.stream.AbstractPipeline.copyInto(java.base@25.0.4.1/AbstractPipeline.java:570)
	at java.util.stream.AbstractPipeline.wrapAndCopyInto(java.base@25.0.4.1/AbstractPipeline.java:560)
	at java.util.stream.ForEachOps$ForEachOp.evaluateSequential(java.base@25.0.4.1/ForEachOps.java:153)
	at java.util.stream.ForEachOps$ForEachOp$OfRef.evaluateSequential(java.base@25.0.4.1/ForEachOps.java:176)
	at java.util.stream.AbstractPipeline.evaluate(java.base@25.0.4.1/AbstractPipeline.java:265)
	at java.util.stream.ReferencePipeline.forEach(java.base@25.0.4.1/ReferencePipeline.java:632)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.scan(NestedJarFileContentionInitializer.java:102)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$initialize$2(NestedJarFileContentionInitializer.java:46)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x000002000118f968.accept(Unknown Source)
	at java.lang.Iterable.forEach(java.base@25.0.4.1/Iterable.java:75)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$initialize$1(NestedJarFileContentionInitializer.java:46)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x000002000118e480.run(Unknown Source)
	at java.util.concurrent.ThreadPerTaskExecutor$TaskRunner.run(java.base@25.0.4.1/ThreadPerTaskExecutor.java:291)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.VirtualThread.run(java.base@25.0.4.1/VirtualThread.java:460)
	at java.lang.VirtualThread$VThreadContinuation$1.run(java.base@25.0.4.1/VirtualThread.java:252)
	at jdk.internal.vm.Continuation.enter0(java.base@25.0.4.1/Continuation.java:325)
	at jdk.internal.vm.Continuation.enter(java.base@25.0.4.1/Continuation.java:316)

"ForkJoinPool-1-worker-2" #27 [33795] daemon prio=5 os_prio=31 cpu=14112.85ms elapsed=14.18s tid=0x0000000726fd7000  [0x000000016ebb1000]
   Carrying virtual thread #30
	at jdk.internal.vm.Continuation.run(java.base@25.0.4.1/Continuation.java:251)
	at java.lang.VirtualThread.runContinuation(java.base@25.0.4.1/VirtualThread.java:297)
	at java.lang.VirtualThread$$Lambda/0x0000020001143710.run(java.base@25.0.4.1/Unknown Source)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1753)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1745)
	at java.util.concurrent.ForkJoinTask$InterruptibleTask.exec(java.base@25.0.4.1/ForkJoinTask.java:1662)
	at java.util.concurrent.ForkJoinTask.doExec(java.base@25.0.4.1/ForkJoinTask.java:511)
	at java.util.concurrent.ForkJoinPool$WorkQueue.topLevelExec(java.base@25.0.4.1/ForkJoinPool.java:1450)
	at java.util.concurrent.ForkJoinPool.runWorker(java.base@25.0.4.1/ForkJoinPool.java:2019)
	at java.util.concurrent.ForkJoinWorkerThread.run(java.base@25.0.4.1/ForkJoinWorkerThread.java:187)
   Mounted virtual thread #30
	at org.springframework.web.util.RfcUriParser$State$3.handleNext(RfcUriParser.java:169)
	at org.springframework.web.util.RfcUriParser$InternalParser.parse(RfcUriParser.java:470)
	at org.springframework.web.util.RfcUriParser.parse(RfcUriParser.java:48)
	at org.springframework.web.util.UriComponentsBuilder.fromUriString(UriComponentsBuilder.java:208)
	at org.springframework.web.util.UriComponentsBuilder.fromUriString(UriComponentsBuilder.java:180)
	at org.springframework.web.util.DefaultUriBuilderFactory$DefaultUriBuilder.parseUri(DefaultUriBuilderFactory.java:307)
	at org.springframework.web.util.DefaultUriBuilderFactory$DefaultUriBuilder.initUriComponentsBuilder(DefaultUriBuilderFactory.java:295)
	at org.springframework.web.util.DefaultUriBuilderFactory$DefaultUriBuilder.<init>(DefaultUriBuilderFactory.java:281)
	at org.springframework.web.util.DefaultUriBuilderFactory.uriString(DefaultUriBuilderFactory.java:208)
	at org.springframework.web.util.DefaultUriBuilderFactory.expand(DefaultUriBuilderFactory.java:201)
	at org.springframework.web.client.DefaultRestClient$DefaultRequestBodyUriSpec.uri(DefaultRestClient.java:329)
	at org.springframework.web.client.DefaultRestClient$DefaultRequestBodyUriSpec.uri(DefaultRestClient.java:299)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$initialize$3(NestedJarFileContentionInitializer.java:64)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x000002000118f208.run(Unknown Source)
	at java.util.concurrent.ThreadPerTaskExecutor$TaskRunner.run(java.base@25.0.4.1/ThreadPerTaskExecutor.java:291)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.VirtualThread.run(java.base@25.0.4.1/VirtualThread.java:460)
	at java.lang.VirtualThread$VThreadContinuation$1.run(java.base@25.0.4.1/VirtualThread.java:252)
	at jdk.internal.vm.Continuation.enter0(java.base@25.0.4.1/Continuation.java:325)
	at jdk.internal.vm.Continuation.enter(java.base@25.0.4.1/Continuation.java:316)

"HttpClient-1-SelectorManager" #38 [32779] daemon prio=5 os_prio=31 cpu=0.44ms elapsed=14.12s tid=0x0000000726fd6000 nid=32779 runnable  [0x000000016e382000]
   java.lang.Thread.State: RUNNABLE
	at sun.nio.ch.KQueue.poll(java.base@25.0.4.1/Native Method)
	at sun.nio.ch.KQueueSelectorImpl.doSelect(java.base@25.0.4.1/KQueueSelectorImpl.java:121)
	at sun.nio.ch.SelectorImpl.lockAndDoSelect(java.base@25.0.4.1/SelectorImpl.java:130)
	- locked <0x0000000bdb4b65e8> (a sun.nio.ch.Util$2)
	- locked <0x0000000bdb4b6590> (a sun.nio.ch.KQueueSelectorImpl)
	at sun.nio.ch.SelectorImpl.select(java.base@25.0.4.1/SelectorImpl.java:142)
	at jdk.internal.net.http.HttpClientImpl$SelectorManager.run(java.net.http@25.0.4.1/HttpClientImpl.java:1338)

"GC Thread#1" os_prio=31 cpu=46.68ms elapsed=14.19s tid=0x00000007282a0a00 nid=43011 runnable  

"VM Thread" os_prio=31 cpu=10.59ms elapsed=14.34s tid=0x0000000726cf9400 nid=19459 runnable  

"VM Periodic Task Thread" os_prio=31 cpu=0.26ms elapsed=14.34s tid=0x0000000726cf8c00 nid=20755 waiting on condition  

"G1 Service" os_prio=31 cpu=1.03ms elapsed=14.35s tid=0x0000000727088500 nid=17155 runnable  

"G1 Refine#0" os_prio=31 cpu=3.29ms elapsed=14.35s tid=0x0000000727088000 nid=21507 runnable  

"G1 Conc#0" os_prio=31 cpu=0.02ms elapsed=14.35s tid=0x0000000104876070 nid=16387 runnable  

"G1 Main Marker" os_prio=31 cpu=0.02ms elapsed=14.35s tid=0x0000000104875540 nid=13571 runnable  

"GC Thread#0" os_prio=31 cpu=46.53ms elapsed=14.35s tid=0x0000000104874220 nid=12291 runnable  

JNI global refs: 7, weak refs: 0

Heap
 garbage-first heap   total reserved 12582912K, committed 1155072K, used 93560K [0x0000000bdb000000, 0x0000000edb000000)
  region size 8192K, 11 young (90112K), 1 survivors (8192K)
 Metaspace       used 17836K, committed 18176K, reserved 1114112K
  class space    used 2077K, committed 2240K, reserved 1048576K
```
</details>

<details>
<summary>Second thread dump</summary>

```
2026-09-16 08:20:01
Full thread dump OpenJDK 64-Bit Server VM (25.0.4.1+1-LTS mixed mode, sharing):

Threads class SMR info:
_java_thread_list=0x000000072831c7c0, length=14, elements={
0x000000010486c5e0, 0x0000000726d34000, 0x0000000726d34800, 0x0000000726d35000,
0x0000000726d35800, 0x0000000726d36000, 0x0000000726c9a800, 0x0000000726c9b200,
0x0000000726d36800, 0x0000000726d37000, 0x0000000726887000, 0x0000000726fd4000,
0x0000000726fd7000, 0x0000000726fd6000
}

"main" #3 [8707] prio=5 os_prio=31 cpu=163.51ms elapsed=272.19s tid=0x000000010486c5e0 nid=8707 waiting for monitor entry  [0x000000016bf9d000]
   java.lang.Thread.State: BLOCKED (on object monitor)
	at java.util.jar.JarFile.ensureInitialization(java.base@25.0.4.1/JarFile.java:1042)
	- waiting to lock <0x0000000bdb000810> (a java.util.jar.JarFile)
	at java.util.jar.JavaUtilJarAccessImpl.ensureInitialization(java.base@25.0.4.1/JavaUtilJarAccessImpl.java:42)
	at jdk.internal.loader.URLClassPath$JarLoader$1.getManifest(java.base@25.0.4.1/URLClassPath.java:720)
	at jdk.internal.loader.BuiltinClassLoader.defineClass(java.base@25.0.4.1/BuiltinClassLoader.java:762)
	at jdk.internal.loader.BuiltinClassLoader.findClassOnClassPathOrNull(java.base@25.0.4.1/BuiltinClassLoader.java:691)
	at jdk.internal.loader.BuiltinClassLoader.loadClassOrNull(java.base@25.0.4.1/BuiltinClassLoader.java:620)
	- locked <0x0000000bdb481420> (a java.lang.Object)
	at jdk.internal.loader.BuiltinClassLoader.loadClass(java.base@25.0.4.1/BuiltinClassLoader.java:578)
	at java.lang.ClassLoader.loadClass(java.base@25.0.4.1/ClassLoader.java:490)
	at org.springframework.core.convert.support.GenericConversionService.convert(GenericConversionService.java:181)
	at org.springframework.core.convert.support.GenericConversionService.convert(GenericConversionService.java:165)
	at org.springframework.core.env.AbstractPropertyResolver.convertValueIfNecessary(AbstractPropertyResolver.java:311)
	at org.springframework.boot.context.properties.source.ConfigurationPropertySourcesPropertyResolver.getProperty(ConfigurationPropertySourcesPropertyResolver.java:86)
	at org.springframework.boot.context.properties.source.ConfigurationPropertySourcesPropertyResolver.getProperty(ConfigurationPropertySourcesPropertyResolver.java:64)
	at org.springframework.core.env.AbstractEnvironment.getProperty(AbstractEnvironment.java:552)
	at org.springframework.boot.StartupInfoLogger.lambda$appendPid$0(StartupInfoLogger.java:118)
	at org.springframework.boot.StartupInfoLogger$$Lambda/0x00000200011937c0.call(Unknown Source)
	at org.springframework.boot.StartupInfoLogger.callIfPossible(StartupInfoLogger.java:159)
	at org.springframework.boot.StartupInfoLogger.append(StartupInfoLogger.java:145)
	at org.springframework.boot.StartupInfoLogger.append(StartupInfoLogger.java:141)
	at org.springframework.boot.StartupInfoLogger.appendPid(StartupInfoLogger.java:118)
	at org.springframework.boot.StartupInfoLogger.getStartingMessage(StartupInfoLogger.java:71)
	at org.springframework.boot.StartupInfoLogger$$Lambda/0x0000020001191468.get(Unknown Source)
	at org.springframework.core.log.LogMessage$SupplierMessage.buildString(LogMessage.java:161)
	at org.springframework.core.log.LogMessage.toString(LogMessage.java:71)
	at java.lang.String.valueOf(java.base@25.0.4.1/String.java:4530)
	at org.apache.commons.logging.impl.Slf4jLogFactory$Slf4jLocationAwareLog.log(Slf4jLogFactory.java:126)
	at org.apache.commons.logging.impl.Slf4jLogFactory$Slf4jLocationAwareLog.info(Slf4jLogFactory.java:87)
	at org.springframework.boot.StartupInfoLogger.logStarting(StartupInfoLogger.java:54)
	at org.springframework.boot.SpringApplication.logStartupInfo(SpringApplication.java:636)
	at org.springframework.boot.SpringApplication.prepareContext(SpringApplication.java:397)
	at org.springframework.boot.SpringApplication.run(SpringApplication.java:320)
	at com.github.icikle.nestedjarfile_reproduce.NestedjarfileReproduceApplication.main(NestedjarfileReproduceApplication.java:33)

"Reference Handler" #12 [25603] daemon prio=10 os_prio=31 cpu=0.20ms elapsed=272.17s tid=0x0000000726d34000 nid=25603 waiting on condition  [0x000000016d116000]
   java.lang.Thread.State: RUNNABLE
	at java.lang.ref.Reference.waitForReferencePendingList(java.base@25.0.4.1/Native Method)
	at java.lang.ref.Reference.processPendingReferences(java.base@25.0.4.1/Reference.java:246)
	at java.lang.ref.Reference$ReferenceHandler.run(java.base@25.0.4.1/Reference.java:208)

"Finalizer" #13 [26115] daemon prio=8 os_prio=31 cpu=0.05ms elapsed=272.17s tid=0x0000000726d34800 nid=26115 in Object.wait()  [0x000000016d322000]
   java.lang.Thread.State: WAITING (on object monitor)
	at java.lang.Object.wait0(java.base@25.0.4.1/Native Method)
	- waiting on <0x0000000bdb0000e8> (a java.lang.ref.ReferenceQueue$Lock)
	at java.lang.Object.wait(java.base@25.0.4.1/Object.java:389)
	at java.lang.Object.wait(java.base@25.0.4.1/Object.java:351)
	at java.lang.ref.ReferenceQueue.remove0(java.base@25.0.4.1/ReferenceQueue.java:137)
	at java.lang.ref.ReferenceQueue.remove(java.base@25.0.4.1/ReferenceQueue.java:215)
	- locked <0x0000000bdb0000e8> (a java.lang.ref.ReferenceQueue$Lock)
	at java.lang.ref.Finalizer$FinalizerThread.run(java.base@25.0.4.1/Finalizer.java:165)

"Signal Dispatcher" #14 [26371] daemon prio=9 os_prio=31 cpu=0.11ms elapsed=272.17s tid=0x0000000726d35000 nid=26371 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Service Thread" #15 [26883] daemon prio=9 os_prio=31 cpu=2.33ms elapsed=272.17s tid=0x0000000726d35800 nid=26883 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Monitor Deflation Thread" #16 [27395] daemon prio=9 os_prio=31 cpu=7.55ms elapsed=272.17s tid=0x0000000726d36000 nid=27395 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"C2 CompilerThread0" #17 [27651] daemon prio=9 os_prio=31 cpu=727.59ms elapsed=272.17s tid=0x0000000726c9a800 nid=27651 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE
   No compile task

"C1 CompilerThread0" #18 [27907] daemon prio=9 os_prio=31 cpu=168.76ms elapsed=272.17s tid=0x0000000726c9b200 nid=27907 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE
   No compile task

"Notification Thread" #19 [28931] daemon prio=9 os_prio=31 cpu=0.03ms elapsed=272.17s tid=0x0000000726d36800 nid=28931 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Common-Cleaner" #20 [28163] daemon prio=8 os_prio=31 cpu=0.18ms elapsed=272.17s tid=0x0000000726d37000 nid=28163 in Object.wait()  [0x000000016e176000]
   java.lang.Thread.State: TIMED_WAITING (on object monitor)
	at java.lang.Object.wait0(java.base@25.0.4.1/Native Method)
	- waiting on <0x0000000bdb0001a0> (a java.lang.ref.ReferenceQueue$Lock)
	at java.lang.Object.wait(java.base@25.0.4.1/Object.java:389)
	at java.lang.ref.ReferenceQueue.remove0(java.base@25.0.4.1/ReferenceQueue.java:123)
	at java.lang.ref.ReferenceQueue.remove(java.base@25.0.4.1/ReferenceQueue.java:201)
	- locked <0x0000000bdb0001a0> (a java.lang.ref.ReferenceQueue$Lock)
	at jdk.internal.ref.CleanerImpl.run(java.base@25.0.4.1/CleanerImpl.java:146)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)
	at jdk.internal.misc.InnocuousThread.run(java.base@25.0.4.1/InnocuousThread.java:148)

"VirtualThread-unblocker" #23 [42499] daemon prio=5 os_prio=31 cpu=0.14ms elapsed=272.02s tid=0x0000000726887000 nid=42499 runnable  [0x000000016e79a000]
   java.lang.Thread.State: RUNNABLE
	at java.lang.VirtualThread.takeVirtualThreadListToUnblock(java.base@25.0.4.1/Native Method)
	at java.lang.VirtualThread.unblockVirtualThreads(java.base@25.0.4.1/VirtualThread.java:1519)
	at java.lang.VirtualThread$$Lambda/0x0000020001142df8.run(java.base@25.0.4.1/Unknown Source)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)
	at jdk.internal.misc.InnocuousThread.run(java.base@25.0.4.1/InnocuousThread.java:148)

"ForkJoinPool-1-worker-1" #25 [33283] daemon prio=5 os_prio=31 cpu=271389.36ms elapsed=272.02s tid=0x0000000726fd4000  [0x000000016e9a5000]
   Carrying virtual thread #29
	at jdk.internal.vm.Continuation.run(java.base@25.0.4.1/Continuation.java:251)
	at java.lang.VirtualThread.runContinuation(java.base@25.0.4.1/VirtualThread.java:297)
	at java.lang.VirtualThread$$Lambda/0x0000020001143710.run(java.base@25.0.4.1/Unknown Source)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1753)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1745)
	at java.util.concurrent.ForkJoinTask$InterruptibleTask.exec(java.base@25.0.4.1/ForkJoinTask.java:1662)
	at java.util.concurrent.ForkJoinTask.doExec(java.base@25.0.4.1/ForkJoinTask.java:511)
	at java.util.concurrent.ForkJoinPool$WorkQueue.topLevelExec(java.base@25.0.4.1/ForkJoinPool.java:1450)
	at java.util.concurrent.ForkJoinPool.runWorker(java.base@25.0.4.1/ForkJoinPool.java:2019)
	at java.util.concurrent.ForkJoinWorkerThread.run(java.base@25.0.4.1/ForkJoinWorkerThread.java:187)
   Mounted virtual thread #29
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.busySpin(NestedJarFileContentionInitializer.java:113)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$scan$0(NestedJarFileContentionInitializer.java:104)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x00000200011bf510.accept(Unknown Source)
	at java.util.stream.ForEachOps$ForEachOp$OfRef.accept(java.base@25.0.4.1/ForEachOps.java:186)
	at java.util.stream.ReferencePipeline$2$1.accept(java.base@25.0.4.1/ReferencePipeline.java:197)
	at java.util.Spliterators$ArraySpliterator.forEachRemaining(java.base@25.0.4.1/Spliterators.java:1024)
	at java.util.stream.AbstractPipeline.copyInto(java.base@25.0.4.1/AbstractPipeline.java:570)
	at java.util.stream.AbstractPipeline.wrapAndCopyInto(java.base@25.0.4.1/AbstractPipeline.java:560)
	at java.util.stream.ForEachOps$ForEachOp.evaluateSequential(java.base@25.0.4.1/ForEachOps.java:153)
	at java.util.stream.ForEachOps$ForEachOp$OfRef.evaluateSequential(java.base@25.0.4.1/ForEachOps.java:176)
	at java.util.stream.AbstractPipeline.evaluate(java.base@25.0.4.1/AbstractPipeline.java:265)
	at java.util.stream.ReferencePipeline.forEach(java.base@25.0.4.1/ReferencePipeline.java:632)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.scan(NestedJarFileContentionInitializer.java:102)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$initialize$2(NestedJarFileContentionInitializer.java:46)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x000002000118f968.accept(Unknown Source)
	at java.lang.Iterable.forEach(java.base@25.0.4.1/Iterable.java:75)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$initialize$1(NestedJarFileContentionInitializer.java:46)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x000002000118e480.run(Unknown Source)
	at java.util.concurrent.ThreadPerTaskExecutor$TaskRunner.run(java.base@25.0.4.1/ThreadPerTaskExecutor.java:291)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.VirtualThread.run(java.base@25.0.4.1/VirtualThread.java:460)
	at java.lang.VirtualThread$VThreadContinuation$1.run(java.base@25.0.4.1/VirtualThread.java:252)
	at jdk.internal.vm.Continuation.enter0(java.base@25.0.4.1/Continuation.java:325)
	at jdk.internal.vm.Continuation.enter(java.base@25.0.4.1/Continuation.java:316)

"ForkJoinPool-1-worker-2" #27 [33795] daemon prio=5 os_prio=31 cpu=271304.31ms elapsed=272.02s tid=0x0000000726fd7000  [0x000000016ebb1000]
   Carrying virtual thread #30
	at jdk.internal.vm.Continuation.run(java.base@25.0.4.1/Continuation.java:251)
	at java.lang.VirtualThread.runContinuation(java.base@25.0.4.1/VirtualThread.java:297)
	at java.lang.VirtualThread$$Lambda/0x0000020001143710.run(java.base@25.0.4.1/Unknown Source)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1753)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1745)
	at java.util.concurrent.ForkJoinTask$InterruptibleTask.exec(java.base@25.0.4.1/ForkJoinTask.java:1662)
	at java.util.concurrent.ForkJoinTask.doExec(java.base@25.0.4.1/ForkJoinTask.java:511)
	at java.util.concurrent.ForkJoinPool$WorkQueue.topLevelExec(java.base@25.0.4.1/ForkJoinPool.java:1450)
	at java.util.concurrent.ForkJoinPool.runWorker(java.base@25.0.4.1/ForkJoinPool.java:2019)
	at java.util.concurrent.ForkJoinWorkerThread.run(java.base@25.0.4.1/ForkJoinWorkerThread.java:187)
   Mounted virtual thread #30
	at java.net.URI$Parser.parseHostname(java.base@25.0.4.1/URI.java:3566)
	at java.net.URI$Parser.parseServer(java.base@25.0.4.1/URI.java:3402)
	at java.net.URI$Parser.parseAuthority(java.base@25.0.4.1/URI.java:3312)
	at java.net.URI$Parser.parseHierarchical(java.base@25.0.4.1/URI.java:3248)
	at java.net.URI$Parser.parse(java.base@25.0.4.1/URI.java:3204)
	at java.net.URI.<init>(java.base@25.0.4.1/URI.java:649)
	at java.net.URI.create(java.base@25.0.4.1/URI.java:934)
	at org.springframework.web.util.DefaultUriBuilderFactory$DefaultUriBuilder.createUri(DefaultUriBuilderFactory.java:464)
	at org.springframework.web.util.DefaultUriBuilderFactory$DefaultUriBuilder.build(DefaultUriBuilderFactory.java:457)
	at org.springframework.web.util.DefaultUriBuilderFactory.expand(DefaultUriBuilderFactory.java:201)
	at org.springframework.web.client.DefaultRestClient$DefaultRequestBodyUriSpec.uri(DefaultRestClient.java:329)
	at org.springframework.web.client.DefaultRestClient$DefaultRequestBodyUriSpec.uri(DefaultRestClient.java:299)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$initialize$3(NestedJarFileContentionInitializer.java:64)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x000002000118f208.run(Unknown Source)
	at java.util.concurrent.ThreadPerTaskExecutor$TaskRunner.run(java.base@25.0.4.1/ThreadPerTaskExecutor.java:291)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.VirtualThread.run(java.base@25.0.4.1/VirtualThread.java:460)
	at java.lang.VirtualThread$VThreadContinuation$1.run(java.base@25.0.4.1/VirtualThread.java:252)
	at jdk.internal.vm.Continuation.enter0(java.base@25.0.4.1/Continuation.java:325)
	at jdk.internal.vm.Continuation.enter(java.base@25.0.4.1/Continuation.java:316)

"HttpClient-1-SelectorManager" #38 [32779] daemon prio=5 os_prio=31 cpu=5.00ms elapsed=271.96s tid=0x0000000726fd6000 nid=32779 runnable  [0x000000016e382000]
   java.lang.Thread.State: RUNNABLE
	at sun.nio.ch.KQueue.poll(java.base@25.0.4.1/Native Method)
	at sun.nio.ch.KQueueSelectorImpl.doSelect(java.base@25.0.4.1/KQueueSelectorImpl.java:121)
	at sun.nio.ch.SelectorImpl.lockAndDoSelect(java.base@25.0.4.1/SelectorImpl.java:130)
	- locked <0x0000000bdb4b65e8> (a sun.nio.ch.Util$2)
	- locked <0x0000000bdb4b6590> (a sun.nio.ch.KQueueSelectorImpl)
	at sun.nio.ch.SelectorImpl.select(java.base@25.0.4.1/SelectorImpl.java:142)
	at jdk.internal.net.http.HttpClientImpl$SelectorManager.run(java.net.http@25.0.4.1/HttpClientImpl.java:1338)

"GC Thread#1" os_prio=31 cpu=271.38ms elapsed=272.03s tid=0x00000007282a0a00 nid=43011 runnable  

"VM Thread" os_prio=31 cpu=177.04ms elapsed=272.18s tid=0x0000000726cf9400 nid=19459 runnable  

"VM Periodic Task Thread" os_prio=31 cpu=1.16ms elapsed=272.18s tid=0x0000000726cf8c00 nid=20755 waiting on condition  

"G1 Service" os_prio=31 cpu=18.95ms elapsed=272.19s tid=0x0000000727088500 nid=17155 runnable  

"G1 Refine#0" os_prio=31 cpu=78.24ms elapsed=272.19s tid=0x0000000727088000 nid=21507 runnable  

"G1 Conc#0" os_prio=31 cpu=0.02ms elapsed=272.19s tid=0x0000000104876070 nid=16387 runnable  

"G1 Main Marker" os_prio=31 cpu=0.02ms elapsed=272.19s tid=0x0000000104875540 nid=13571 runnable  

"GC Thread#0" os_prio=31 cpu=271.43ms elapsed=272.19s tid=0x0000000104874220 nid=12291 runnable  

JNI global refs: 7, weak refs: 0

Heap
 garbage-first heap   total reserved 12582912K, committed 1155072K, used 449920K [0x0000000bdb000000, 0x0000000edb000000)
  region size 8192K, 55 young (450560K), 1 survivors (8192K)
 Metaspace       used 17875K, committed 18176K, reserved 1114112K
  class space    used 2077K, committed 2240K, reserved 1048576K
```
</details>

In both cases, the main thread is stuck waiting to lock a `JarFile` instance:

```
at java.util.jar.JarFile.ensureInitialization(java.base@25.0.4.1/JarFile.java:1042)
- waiting to lock <0x0000000bdb000810> (a java.util.jar.JarFile)
at java.util.jar.JavaUtilJarAccessImpl.ensureInitialization(java.base@25.0.4.1/JavaUtilJarAccessImpl.java:42)
at jdk.internal.loader.URLClassPath$JarLoader$1.getManifest(java.base@25.0.4.1/URLClassPath.java:720)
```

```
at java.util.jar.JarFile.ensureInitialization(java.base@25.0.4.1/JarFile.java:1042)
- waiting to lock <0x0000000bdb000810> (a java.util.jar.JarFile)
at java.util.jar.JavaUtilJarAccessImpl.ensureInitialization(java.base@25.0.4.1/JavaUtilJarAccessImpl.java:42)
at jdk.internal.loader.URLClassPath$JarLoader$1.getManifest(java.base@25.0.4.1/URLClassPath.java:720)
```

As before, the thread that's holding the lock doesn't appear in the thread dump.

Lowering the processor count to 1 makes the immediate hang occur more frequently. Increasing it to 4 allows the application to start reliably but the scanning performed by `NestedJarFileContentionInitializer` does not complete:

<details>
<summary>Thread dump</summary>

```
2026-09-16 08:47:03
Full thread dump OpenJDK 64-Bit Server VM (25.0.4.1+1-LTS mixed mode, sharing):

Threads class SMR info:
_java_thread_list=0x0000000b7e29da60, length=33, elements={
0x0000000102ac7f90, 0x0000000b7d111000, 0x0000000b7d111800, 0x0000000b7d112000,
0x0000000b7d112800, 0x0000000b7d113000, 0x0000000b7d06de00, 0x0000000b7d06e800,
0x0000000b7d113800, 0x0000000b7d120000, 0x0000000b7d363000, 0x0000000b7d363800,
0x0000000b7d2db800, 0x0000000b7d2da800, 0x0000000b7d3e4000, 0x0000000b7ec11000,
0x0000000b7e1cc800, 0x0000000b7e1cd800, 0x0000000b7e1cf000, 0x0000000b7ee2e800,
0x0000000b7ee2d000, 0x0000000b7ee2f800, 0x0000000b7ec8a000, 0x0000000b7e28c000,
0x0000000b7e28c800, 0x0000000b7e28d000, 0x0000000b7e28e000, 0x0000000b7e28e800,
0x0000000b7e28f000, 0x0000000b7e28d800, 0x0000000b7e28f800, 0x0000000b7d361800,
0x0000000b7d2da000
}

"main" #3 [9475] prio=5 os_prio=31 cpu=756.08ms elapsed=21.80s tid=0x0000000102ac7f90 nid=9475 waiting on condition  [0x000000016d64a000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501b8ecb8> (a java.util.concurrent.CountDownLatch$Sync)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:223)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer.acquire(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:790)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer.acquireSharedInterruptibly(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1139)
	at java.util.concurrent.CountDownLatch.await(java.base@25.0.4.1/CountDownLatch.java:230)
	at com.github.icikle.nestedjarfile_reproduce.NestedjarfileReproduceApplication$AppRunner.onApplicationEvent(NestedjarfileReproduceApplication.java:163)
	at org.springframework.context.event.SimpleApplicationEventMulticaster.doInvokeListener(SimpleApplicationEventMulticaster.java:180)
	at org.springframework.context.event.SimpleApplicationEventMulticaster.invokeListener(SimpleApplicationEventMulticaster.java:173)
	at org.springframework.context.event.SimpleApplicationEventMulticaster.multicastEvent(SimpleApplicationEventMulticaster.java:151)
	at org.springframework.context.support.AbstractApplicationContext.publishEvent(AbstractApplicationContext.java:448)
	at org.springframework.context.support.AbstractApplicationContext.publishEvent(AbstractApplicationContext.java:381)
	at org.springframework.boot.context.event.EventPublishingRunListener.started(EventPublishingRunListener.java:104)
	at org.springframework.boot.SpringApplicationRunListeners.lambda$started$0(SpringApplicationRunListeners.java:78)
	at org.springframework.boot.SpringApplicationRunListeners$$Lambda/0x00000f00014bbaf8.accept(Unknown Source)
	at java.util.ImmutableCollections$List12.forEach(java.base@25.0.4.1/ImmutableCollections.java:681)
	at org.springframework.boot.SpringApplicationRunListeners.doWithListeners(SpringApplicationRunListeners.java:123)
	at org.springframework.boot.SpringApplicationRunListeners.doWithListeners(SpringApplicationRunListeners.java:117)
	at org.springframework.boot.SpringApplicationRunListeners.started(SpringApplicationRunListeners.java:78)
	at org.springframework.boot.SpringApplication.run(SpringApplication.java:327)
	at com.github.icikle.nestedjarfile_reproduce.NestedjarfileReproduceApplication.main(NestedjarfileReproduceApplication.java:33)

"Reference Handler" #13 [25603] daemon prio=10 os_prio=31 cpu=0.72ms elapsed=21.78s tid=0x0000000b7d111000 nid=25603 waiting on condition  [0x000000016e7c2000]
   java.lang.Thread.State: RUNNABLE
	at java.lang.ref.Reference.waitForReferencePendingList(java.base@25.0.4.1/Native Method)
	at java.lang.ref.Reference.processPendingReferences(java.base@25.0.4.1/Reference.java:246)
	at java.lang.ref.Reference$ReferenceHandler.run(java.base@25.0.4.1/Reference.java:208)

"Finalizer" #14 [25859] daemon prio=8 os_prio=31 cpu=0.05ms elapsed=21.78s tid=0x0000000b7d111800 nid=25859 in Object.wait()  [0x000000016e9ce000]
   java.lang.Thread.State: WAITING (on object monitor)
	at java.lang.Object.wait0(java.base@25.0.4.1/Native Method)
	- waiting on <0x0000000501001098> (a java.lang.ref.ReferenceQueue$Lock)
	at java.lang.Object.wait(java.base@25.0.4.1/Object.java:389)
	at java.lang.Object.wait(java.base@25.0.4.1/Object.java:351)
	at java.lang.ref.ReferenceQueue.remove0(java.base@25.0.4.1/ReferenceQueue.java:137)
	at java.lang.ref.ReferenceQueue.remove(java.base@25.0.4.1/ReferenceQueue.java:215)
	- locked <0x0000000501001098> (a java.lang.ref.ReferenceQueue$Lock)
	at java.lang.ref.Finalizer$FinalizerThread.run(java.base@25.0.4.1/Finalizer.java:165)

"Signal Dispatcher" #15 [26371] daemon prio=9 os_prio=31 cpu=0.11ms elapsed=21.78s tid=0x0000000b7d112000 nid=26371 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Service Thread" #16 [29699] daemon prio=9 os_prio=31 cpu=2.30ms elapsed=21.78s tid=0x0000000b7d112800 nid=29699 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Monitor Deflation Thread" #17 [27139] daemon prio=9 os_prio=31 cpu=0.66ms elapsed=21.78s tid=0x0000000b7d113000 nid=27139 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"C2 CompilerThread0" #18 [29187] daemon prio=9 os_prio=31 cpu=907.62ms elapsed=21.78s tid=0x0000000b7d06de00 nid=29187 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE
   No compile task

"C1 CompilerThread0" #20 [28931] daemon prio=9 os_prio=31 cpu=458.48ms elapsed=21.78s tid=0x0000000b7d06e800 nid=28931 waiting on condition  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE
   No compile task

"Notification Thread" #21 [27651] daemon prio=9 os_prio=31 cpu=91.45ms elapsed=21.78s tid=0x0000000b7d113800 nid=27651 runnable  [0x0000000000000000]
   java.lang.Thread.State: RUNNABLE

"Common-Cleaner" #22 [27907] daemon prio=8 os_prio=31 cpu=0.04ms elapsed=21.78s tid=0x0000000b7d120000 nid=27907 in Object.wait()  [0x000000016f822000]
   java.lang.Thread.State: TIMED_WAITING (on object monitor)
	at java.lang.Object.wait0(java.base@25.0.4.1/Native Method)
	- waiting on <0x0000000501001978> (a java.lang.ref.ReferenceQueue$Lock)
	at java.lang.Object.wait(java.base@25.0.4.1/Object.java:389)
	at java.lang.ref.ReferenceQueue.remove0(java.base@25.0.4.1/ReferenceQueue.java:123)
	at java.lang.ref.ReferenceQueue.remove(java.base@25.0.4.1/ReferenceQueue.java:201)
	- locked <0x0000000501001978> (a java.lang.ref.ReferenceQueue$Lock)
	at jdk.internal.ref.CleanerImpl.run(java.base@25.0.4.1/CleanerImpl.java:146)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)
	at jdk.internal.misc.InnocuousThread.run(java.base@25.0.4.1/InnocuousThread.java:148)

"VirtualThread-unblocker" #27 [42243] daemon prio=5 os_prio=31 cpu=0.36ms elapsed=21.63s tid=0x0000000b7d363000 nid=42243 runnable  [0x000000017046a000]
   java.lang.Thread.State: RUNNABLE
	at java.lang.VirtualThread.takeVirtualThreadListToUnblock(java.base@25.0.4.1/Native Method)
	at java.lang.VirtualThread.unblockVirtualThreads(java.base@25.0.4.1/VirtualThread.java:1519)
	at java.lang.VirtualThread$$Lambda/0x00000f0001163b90.run(java.base@25.0.4.1/Unknown Source)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)
	at jdk.internal.misc.InnocuousThread.run(java.base@25.0.4.1/InnocuousThread.java:148)

"ForkJoinPool-1-worker-1" #29 [41731] daemon prio=5 os_prio=31 cpu=21420.16ms elapsed=21.63s tid=0x0000000b7d363800  [0x0000000170675000]
   Carrying virtual thread #28
	at jdk.internal.vm.Continuation.run(java.base@25.0.4.1/Continuation.java:254)
	at java.lang.VirtualThread.runContinuation(java.base@25.0.4.1/VirtualThread.java:297)
	at java.lang.VirtualThread$$Lambda/0x00000f0001164260.run(java.base@25.0.4.1/Unknown Source)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1753)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1745)
	at java.util.concurrent.ForkJoinTask$InterruptibleTask.exec(java.base@25.0.4.1/ForkJoinTask.java:1662)
	at java.util.concurrent.ForkJoinTask.doExec(java.base@25.0.4.1/ForkJoinTask.java:511)
	at java.util.concurrent.ForkJoinPool$WorkQueue.topLevelExec(java.base@25.0.4.1/ForkJoinPool.java:1450)
	at java.util.concurrent.ForkJoinPool.runWorker(java.base@25.0.4.1/ForkJoinPool.java:2019)
	at java.util.concurrent.ForkJoinWorkerThread.run(java.base@25.0.4.1/ForkJoinWorkerThread.java:187)
   Mounted virtual thread #28
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.busySpin(NestedJarFileContentionInitializer.java:113)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$scan$0(NestedJarFileContentionInitializer.java:104)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x00000f00011a69b0.accept(Unknown Source)
	at java.util.stream.ForEachOps$ForEachOp$OfRef.accept(java.base@25.0.4.1/ForEachOps.java:186)
	at java.util.stream.ReferencePipeline$2$1.accept(java.base@25.0.4.1/ReferencePipeline.java:197)
	at java.util.Spliterators$ArraySpliterator.forEachRemaining(java.base@25.0.4.1/Spliterators.java:1024)
	at java.util.stream.AbstractPipeline.copyInto(java.base@25.0.4.1/AbstractPipeline.java:570)
	at java.util.stream.AbstractPipeline.wrapAndCopyInto(java.base@25.0.4.1/AbstractPipeline.java:560)
	at java.util.stream.ForEachOps$ForEachOp.evaluateSequential(java.base@25.0.4.1/ForEachOps.java:153)
	at java.util.stream.ForEachOps$ForEachOp$OfRef.evaluateSequential(java.base@25.0.4.1/ForEachOps.java:176)
	at java.util.stream.AbstractPipeline.evaluate(java.base@25.0.4.1/AbstractPipeline.java:265)
	at java.util.stream.ReferencePipeline.forEach(java.base@25.0.4.1/ReferencePipeline.java:632)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.scan(NestedJarFileContentionInitializer.java:102)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$initialize$2(NestedJarFileContentionInitializer.java:46)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x00000f00011553e8.accept(Unknown Source)
	at java.lang.Iterable.forEach(java.base@25.0.4.1/Iterable.java:75)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$initialize$1(NestedJarFileContentionInitializer.java:46)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x00000f000114eb60.run(Unknown Source)
	at java.util.concurrent.ThreadPerTaskExecutor$TaskRunner.run(java.base@25.0.4.1/ThreadPerTaskExecutor.java:291)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.VirtualThread.run(java.base@25.0.4.1/VirtualThread.java:460)
	at java.lang.VirtualThread$VThreadContinuation$1.run(java.base@25.0.4.1/VirtualThread.java:252)
	at jdk.internal.vm.Continuation.enter0(java.base@25.0.4.1/Continuation.java:325)
	at jdk.internal.vm.Continuation.enter(java.base@25.0.4.1/Continuation.java:316)

"ForkJoinPool-1-worker-2" #31 [41219] daemon prio=5 os_prio=31 cpu=21396.02ms elapsed=21.63s tid=0x0000000b7d2db800  [0x0000000170882000]
   Carrying virtual thread #36
	at jdk.internal.vm.Continuation.run(java.base@25.0.4.1/Continuation.java:254)
	at java.lang.VirtualThread.runContinuation(java.base@25.0.4.1/VirtualThread.java:297)
	at java.lang.VirtualThread$$Lambda/0x00000f0001164260.run(java.base@25.0.4.1/Unknown Source)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1753)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1745)
	at java.util.concurrent.ForkJoinTask$InterruptibleTask.exec(java.base@25.0.4.1/ForkJoinTask.java:1662)
	at java.util.concurrent.ForkJoinTask.doExec(java.base@25.0.4.1/ForkJoinTask.java:511)
	at java.util.concurrent.ForkJoinPool$WorkQueue.topLevelExec(java.base@25.0.4.1/ForkJoinPool.java:1450)
	at java.util.concurrent.ForkJoinPool.runWorker(java.base@25.0.4.1/ForkJoinPool.java:2019)
	at java.util.concurrent.ForkJoinWorkerThread.run(java.base@25.0.4.1/ForkJoinWorkerThread.java:187)
   Mounted virtual thread #36
	at org.springframework.web.util.HierarchicalUriComponents.encodeUriComponent(HierarchicalUriComponents.java:339)
	at org.springframework.web.util.HierarchicalUriComponents$UriTemplateEncoder.append(HierarchicalUriComponents.java:854)
	at org.springframework.web.util.HierarchicalUriComponents$UriTemplateEncoder.apply(HierarchicalUriComponents.java:800)
	at org.springframework.web.util.HierarchicalUriComponents$UriTemplateEncoder.apply(HierarchicalUriComponents.java:762)
	at org.springframework.web.util.HierarchicalUriComponents$FullPathComponent.encode(HierarchicalUriComponents.java:908)
	at org.springframework.web.util.HierarchicalUriComponents.encodeTemplate(HierarchicalUriComponents.java:267)
	at org.springframework.web.util.UriComponentsBuilder.buildInternal(UriComponentsBuilder.java:293)
	at org.springframework.web.util.UriComponentsBuilder.build(UriComponentsBuilder.java:279)
	at org.springframework.web.util.UriComponentsBuilder.build(UriComponentsBuilder.java:266)
	at org.springframework.web.util.DefaultUriBuilderFactory$DefaultUriBuilder.build(DefaultUriBuilderFactory.java:456)
	at org.springframework.web.util.DefaultUriBuilderFactory.expand(DefaultUriBuilderFactory.java:201)
	at org.springframework.web.client.DefaultRestClient$DefaultRequestBodyUriSpec.uri(DefaultRestClient.java:329)
	at org.springframework.web.client.DefaultRestClient$DefaultRequestBodyUriSpec.uri(DefaultRestClient.java:299)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$initialize$3(NestedJarFileContentionInitializer.java:64)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x00000f0001156dc0.run(Unknown Source)
	at java.util.concurrent.ThreadPerTaskExecutor$TaskRunner.run(java.base@25.0.4.1/ThreadPerTaskExecutor.java:291)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.VirtualThread.run(java.base@25.0.4.1/VirtualThread.java:460)
	at java.lang.VirtualThread$VThreadContinuation$1.run(java.base@25.0.4.1/VirtualThread.java:252)
	at jdk.internal.vm.Continuation.enter0(java.base@25.0.4.1/Continuation.java:325)
	at jdk.internal.vm.Continuation.enter(java.base@25.0.4.1/Continuation.java:316)

"ForkJoinPool-1-worker-3" #32 [34563] daemon prio=5 os_prio=31 cpu=21408.30ms elapsed=21.63s tid=0x0000000b7d2da800  [0x0000000170a8e000]
   Carrying virtual thread #42
	at jdk.internal.vm.Continuation.run(java.base@25.0.4.1/Continuation.java:254)
	at java.lang.VirtualThread.runContinuation(java.base@25.0.4.1/VirtualThread.java:297)
	at java.lang.VirtualThread$$Lambda/0x00000f0001164260.run(java.base@25.0.4.1/Unknown Source)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1753)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1745)
	at java.util.concurrent.ForkJoinTask$InterruptibleTask.exec(java.base@25.0.4.1/ForkJoinTask.java:1662)
	at java.util.concurrent.ForkJoinTask.doExec(java.base@25.0.4.1/ForkJoinTask.java:511)
	at java.util.concurrent.ForkJoinPool$WorkQueue.topLevelExec(java.base@25.0.4.1/ForkJoinPool.java:1450)
	at java.util.concurrent.ForkJoinPool.runWorker(java.base@25.0.4.1/ForkJoinPool.java:2019)
	at java.util.concurrent.ForkJoinWorkerThread.run(java.base@25.0.4.1/ForkJoinWorkerThread.java:187)
   Mounted virtual thread #42
	at org.springframework.web.util.HierarchicalUriComponents$UriTemplateEncoder.apply(HierarchicalUriComponents.java:762)
	at org.springframework.web.util.HierarchicalUriComponents$FullPathComponent.encode(HierarchicalUriComponents.java:908)
	at org.springframework.web.util.HierarchicalUriComponents.encodeTemplate(HierarchicalUriComponents.java:267)
	at org.springframework.web.util.UriComponentsBuilder.buildInternal(UriComponentsBuilder.java:293)
	at org.springframework.web.util.UriComponentsBuilder.build(UriComponentsBuilder.java:279)
	at org.springframework.web.util.UriComponentsBuilder.build(UriComponentsBuilder.java:266)
	at org.springframework.web.util.DefaultUriBuilderFactory$DefaultUriBuilder.build(DefaultUriBuilderFactory.java:456)
	at org.springframework.web.util.DefaultUriBuilderFactory.expand(DefaultUriBuilderFactory.java:201)
	at org.springframework.web.client.DefaultRestClient$DefaultRequestBodyUriSpec.uri(DefaultRestClient.java:329)
	at org.springframework.web.client.DefaultRestClient$DefaultRequestBodyUriSpec.uri(DefaultRestClient.java:299)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$initialize$3(NestedJarFileContentionInitializer.java:64)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x00000f0001156dc0.run(Unknown Source)
	at java.util.concurrent.ThreadPerTaskExecutor$TaskRunner.run(java.base@25.0.4.1/ThreadPerTaskExecutor.java:291)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.VirtualThread.run(java.base@25.0.4.1/VirtualThread.java:460)
	at java.lang.VirtualThread$VThreadContinuation$1.run(java.base@25.0.4.1/VirtualThread.java:252)
	at jdk.internal.vm.Continuation.enter0(java.base@25.0.4.1/Continuation.java:325)
	at jdk.internal.vm.Continuation.enter(java.base@25.0.4.1/Continuation.java:316)

"ForkJoinPool-1-worker-4" #34 [35075] daemon prio=5 os_prio=31 cpu=21407.66ms elapsed=21.63s tid=0x0000000b7d3e4000  [0x0000000170c9a000]
   Carrying virtual thread #41
	at jdk.internal.vm.Continuation.run(java.base@25.0.4.1/Continuation.java:254)
	at java.lang.VirtualThread.runContinuation(java.base@25.0.4.1/VirtualThread.java:297)
	at java.lang.VirtualThread$$Lambda/0x00000f0001164260.run(java.base@25.0.4.1/Unknown Source)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1753)
	at java.util.concurrent.ForkJoinTask$RunnableExecuteAction.compute(java.base@25.0.4.1/ForkJoinTask.java:1745)
	at java.util.concurrent.ForkJoinTask$InterruptibleTask.exec(java.base@25.0.4.1/ForkJoinTask.java:1662)
	at java.util.concurrent.ForkJoinTask.doExec(java.base@25.0.4.1/ForkJoinTask.java:511)
	at java.util.concurrent.ForkJoinPool$WorkQueue.topLevelExec(java.base@25.0.4.1/ForkJoinPool.java:1450)
	at java.util.concurrent.ForkJoinPool.runWorker(java.base@25.0.4.1/ForkJoinPool.java:2019)
	at java.util.concurrent.ForkJoinWorkerThread.run(java.base@25.0.4.1/ForkJoinWorkerThread.java:187)
   Mounted virtual thread #41
	at java.net.URI.<init>(java.base@25.0.4.1/URI.java:649)
	at java.net.URI.create(java.base@25.0.4.1/URI.java:934)
	at org.springframework.web.util.DefaultUriBuilderFactory$DefaultUriBuilder.createUri(DefaultUriBuilderFactory.java:464)
	at org.springframework.web.util.DefaultUriBuilderFactory$DefaultUriBuilder.build(DefaultUriBuilderFactory.java:457)
	at org.springframework.web.util.DefaultUriBuilderFactory.expand(DefaultUriBuilderFactory.java:201)
	at org.springframework.web.client.DefaultRestClient$DefaultRequestBodyUriSpec.uri(DefaultRestClient.java:329)
	at org.springframework.web.client.DefaultRestClient$DefaultRequestBodyUriSpec.uri(DefaultRestClient.java:299)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer.lambda$initialize$3(NestedJarFileContentionInitializer.java:64)
	at com.github.icikle.nestedjarfile_reproduce.NestedJarFileContentionInitializer$$Lambda/0x00000f0001156dc0.run(Unknown Source)
	at java.util.concurrent.ThreadPerTaskExecutor$TaskRunner.run(java.base@25.0.4.1/ThreadPerTaskExecutor.java:291)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.VirtualThread.run(java.base@25.0.4.1/VirtualThread.java:460)
	at java.lang.VirtualThread$VThreadContinuation$1.run(java.base@25.0.4.1/VirtualThread.java:252)
	at jdk.internal.vm.Continuation.enter0(java.base@25.0.4.1/Continuation.java:325)
	at jdk.internal.vm.Continuation.enter(java.base@25.0.4.1/Continuation.java:316)

"HttpClient-6-SelectorManager" #46 [43299] daemon prio=5 os_prio=31 cpu=0.68ms elapsed=21.56s tid=0x0000000b7ec11000 nid=43299 runnable  [0x000000016fc3a000]
   java.lang.Thread.State: RUNNABLE
	at sun.nio.ch.KQueue.poll(java.base@25.0.4.1/Native Method)
	at sun.nio.ch.KQueueSelectorImpl.doSelect(java.base@25.0.4.1/KQueueSelectorImpl.java:121)
	at sun.nio.ch.SelectorImpl.lockAndDoSelect(java.base@25.0.4.1/SelectorImpl.java:130)
	- locked <0x0000000501002e18> (a sun.nio.ch.Util$2)
	- locked <0x0000000501002cc0> (a sun.nio.ch.KQueueSelectorImpl)
	at sun.nio.ch.SelectorImpl.select(java.base@25.0.4.1/SelectorImpl.java:142)
	at jdk.internal.net.http.HttpClientImpl$SelectorManager.run(java.net.http@25.0.4.1/HttpClientImpl.java:1338)

"Catalina-utility-1" #48 [35331] prio=1 os_prio=31 cpu=2.18ms elapsed=21.17s tid=0x0000000b7e1cc800 nid=35331 waiting on condition  [0x0000000170ea6000]
   java.lang.Thread.State: TIMED_WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501953a98> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.parkNanos(java.base@25.0.4.1/LockSupport.java:271)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.awaitNanos(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1803)
	at java.util.concurrent.ScheduledThreadPoolExecutor$DelayedWorkQueue.take(java.base@25.0.4.1/ScheduledThreadPoolExecutor.java:1166)
	at java.util.concurrent.ScheduledThreadPoolExecutor$DelayedWorkQueue.take(java.base@25.0.4.1/ScheduledThreadPoolExecutor.java:883)
	at java.util.concurrent.ThreadPoolExecutor.getTask(java.base@25.0.4.1/ThreadPoolExecutor.java:1016)
	at java.util.concurrent.ThreadPoolExecutor.runWorker(java.base@25.0.4.1/ThreadPoolExecutor.java:1076)
	at java.util.concurrent.ThreadPoolExecutor$Worker.run(java.base@25.0.4.1/ThreadPoolExecutor.java:614)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"Catalina-utility-2" #49 [35587] prio=1 os_prio=31 cpu=2.05ms elapsed=21.17s tid=0x0000000b7e1cd800 nid=35587 waiting on condition  [0x00000001710b2000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501953a98> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:369)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionNode.block(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:520)
	at java.util.concurrent.ForkJoinPool.unmanagedBlock(java.base@25.0.4.1/ForkJoinPool.java:4364)
	at java.util.concurrent.ForkJoinPool.managedBlock(java.base@25.0.4.1/ForkJoinPool.java:4310)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.await(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1752)
	at java.util.concurrent.ScheduledThreadPoolExecutor$DelayedWorkQueue.take(java.base@25.0.4.1/ScheduledThreadPoolExecutor.java:1161)
	at java.util.concurrent.ScheduledThreadPoolExecutor$DelayedWorkQueue.take(java.base@25.0.4.1/ScheduledThreadPoolExecutor.java:883)
	at java.util.concurrent.ThreadPoolExecutor.getTask(java.base@25.0.4.1/ThreadPoolExecutor.java:1016)
	at java.util.concurrent.ThreadPoolExecutor.runWorker(java.base@25.0.4.1/ThreadPoolExecutor.java:1076)
	at java.util.concurrent.ThreadPoolExecutor$Worker.run(java.base@25.0.4.1/ThreadPoolExecutor.java:614)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"container-0" #50 [35843] prio=5 os_prio=31 cpu=0.15ms elapsed=21.17s tid=0x0000000b7e1cf000 nid=35843 waiting on condition  [0x00000001712be000]
   java.lang.Thread.State: TIMED_WAITING (sleeping)
	at java.lang.Thread.sleepNanos0(java.base@25.0.4.1/Native Method)
	at java.lang.Thread.sleepNanos(java.base@25.0.4.1/Thread.java:509)
	at java.lang.Thread.sleep(java.base@25.0.4.1/Thread.java:540)
	at org.apache.catalina.core.StandardServer.await(StandardServer.java:522)
	at org.springframework.boot.tomcat.TomcatWebServer$1.run(TomcatWebServer.java:216)

"http-nio-8080-exec-1" #51 [40195] daemon prio=5 os_prio=31 cpu=0.10ms elapsed=21.01s tid=0x0000000b7ee2e800 nid=40195 waiting on condition  [0x00000001714ca000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501b9b110> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:369)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionNode.block(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:520)
	at java.util.concurrent.ForkJoinPool.unmanagedBlock(java.base@25.0.4.1/ForkJoinPool.java:4364)
	at java.util.concurrent.ForkJoinPool.managedBlock(java.base@25.0.4.1/ForkJoinPool.java:4310)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.await(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1752)
	at java.util.concurrent.LinkedBlockingQueue.take(java.base@25.0.4.1/LinkedBlockingQueue.java:435)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:132)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:32)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.getTask(ThreadPoolExecutor.java:889)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:936)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:483)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"http-nio-8080-exec-2" #52 [36611] daemon prio=5 os_prio=31 cpu=0.07ms elapsed=21.01s tid=0x0000000b7ee2d000 nid=36611 waiting on condition  [0x00000001716d6000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501b9b110> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:369)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionNode.block(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:520)
	at java.util.concurrent.ForkJoinPool.unmanagedBlock(java.base@25.0.4.1/ForkJoinPool.java:4364)
	at java.util.concurrent.ForkJoinPool.managedBlock(java.base@25.0.4.1/ForkJoinPool.java:4310)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.await(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1752)
	at java.util.concurrent.LinkedBlockingQueue.take(java.base@25.0.4.1/LinkedBlockingQueue.java:435)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:132)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:32)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.getTask(ThreadPoolExecutor.java:889)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:936)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:483)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"http-nio-8080-exec-3" #53 [39683] daemon prio=5 os_prio=31 cpu=0.07ms elapsed=21.01s tid=0x0000000b7ee2f800 nid=39683 waiting on condition  [0x00000001718e2000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501b9b110> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:369)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionNode.block(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:520)
	at java.util.concurrent.ForkJoinPool.unmanagedBlock(java.base@25.0.4.1/ForkJoinPool.java:4364)
	at java.util.concurrent.ForkJoinPool.managedBlock(java.base@25.0.4.1/ForkJoinPool.java:4310)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.await(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1752)
	at java.util.concurrent.LinkedBlockingQueue.take(java.base@25.0.4.1/LinkedBlockingQueue.java:435)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:132)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:32)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.getTask(ThreadPoolExecutor.java:889)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:936)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:483)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"http-nio-8080-exec-4" #54 [36867] daemon prio=5 os_prio=31 cpu=0.04ms elapsed=21.01s tid=0x0000000b7ec8a000 nid=36867 waiting on condition  [0x0000000171aee000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501b9b110> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:369)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionNode.block(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:520)
	at java.util.concurrent.ForkJoinPool.unmanagedBlock(java.base@25.0.4.1/ForkJoinPool.java:4364)
	at java.util.concurrent.ForkJoinPool.managedBlock(java.base@25.0.4.1/ForkJoinPool.java:4310)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.await(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1752)
	at java.util.concurrent.LinkedBlockingQueue.take(java.base@25.0.4.1/LinkedBlockingQueue.java:435)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:132)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:32)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.getTask(ThreadPoolExecutor.java:889)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:936)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:483)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"http-nio-8080-exec-5" #55 [38915] daemon prio=5 os_prio=31 cpu=0.03ms elapsed=21.01s tid=0x0000000b7e28c000 nid=38915 waiting on condition  [0x0000000171cfa000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501b9b110> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:369)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionNode.block(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:520)
	at java.util.concurrent.ForkJoinPool.unmanagedBlock(java.base@25.0.4.1/ForkJoinPool.java:4364)
	at java.util.concurrent.ForkJoinPool.managedBlock(java.base@25.0.4.1/ForkJoinPool.java:4310)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.await(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1752)
	at java.util.concurrent.LinkedBlockingQueue.take(java.base@25.0.4.1/LinkedBlockingQueue.java:435)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:132)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:32)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.getTask(ThreadPoolExecutor.java:889)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:936)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:483)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"http-nio-8080-exec-6" #56 [37379] daemon prio=5 os_prio=31 cpu=0.03ms elapsed=21.01s tid=0x0000000b7e28c800 nid=37379 waiting on condition  [0x0000000171f06000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501b9b110> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:369)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionNode.block(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:520)
	at java.util.concurrent.ForkJoinPool.unmanagedBlock(java.base@25.0.4.1/ForkJoinPool.java:4364)
	at java.util.concurrent.ForkJoinPool.managedBlock(java.base@25.0.4.1/ForkJoinPool.java:4310)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.await(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1752)
	at java.util.concurrent.LinkedBlockingQueue.take(java.base@25.0.4.1/LinkedBlockingQueue.java:435)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:132)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:32)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.getTask(ThreadPoolExecutor.java:889)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:936)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:483)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"http-nio-8080-exec-7" #57 [38659] daemon prio=5 os_prio=31 cpu=0.03ms elapsed=21.01s tid=0x0000000b7e28d000 nid=38659 waiting on condition  [0x0000000172112000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501b9b110> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:369)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionNode.block(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:520)
	at java.util.concurrent.ForkJoinPool.unmanagedBlock(java.base@25.0.4.1/ForkJoinPool.java:4364)
	at java.util.concurrent.ForkJoinPool.managedBlock(java.base@25.0.4.1/ForkJoinPool.java:4310)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.await(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1752)
	at java.util.concurrent.LinkedBlockingQueue.take(java.base@25.0.4.1/LinkedBlockingQueue.java:435)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:132)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:32)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.getTask(ThreadPoolExecutor.java:889)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:936)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:483)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"http-nio-8080-exec-8" #58 [37891] daemon prio=5 os_prio=31 cpu=0.03ms elapsed=21.01s tid=0x0000000b7e28e000 nid=37891 waiting on condition  [0x000000017231e000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501b9b110> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:369)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionNode.block(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:520)
	at java.util.concurrent.ForkJoinPool.unmanagedBlock(java.base@25.0.4.1/ForkJoinPool.java:4364)
	at java.util.concurrent.ForkJoinPool.managedBlock(java.base@25.0.4.1/ForkJoinPool.java:4310)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.await(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1752)
	at java.util.concurrent.LinkedBlockingQueue.take(java.base@25.0.4.1/LinkedBlockingQueue.java:435)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:132)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:32)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.getTask(ThreadPoolExecutor.java:889)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:936)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:483)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"http-nio-8080-exec-9" #59 [43523] daemon prio=5 os_prio=31 cpu=0.03ms elapsed=21.01s tid=0x0000000b7e28e800 nid=43523 waiting on condition  [0x000000017252a000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501b9b110> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:369)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionNode.block(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:520)
	at java.util.concurrent.ForkJoinPool.unmanagedBlock(java.base@25.0.4.1/ForkJoinPool.java:4364)
	at java.util.concurrent.ForkJoinPool.managedBlock(java.base@25.0.4.1/ForkJoinPool.java:4310)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.await(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1752)
	at java.util.concurrent.LinkedBlockingQueue.take(java.base@25.0.4.1/LinkedBlockingQueue.java:435)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:132)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:32)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.getTask(ThreadPoolExecutor.java:889)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:936)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:483)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"http-nio-8080-exec-10" #60 [43779] daemon prio=5 os_prio=31 cpu=0.03ms elapsed=21.01s tid=0x0000000b7e28f000 nid=43779 waiting on condition  [0x0000000172736000]
   java.lang.Thread.State: WAITING (parking)
	at jdk.internal.misc.Unsafe.park(java.base@25.0.4.1/Native Method)
	- parking to wait for  <0x0000000501b9b110> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
	at java.util.concurrent.locks.LockSupport.park(java.base@25.0.4.1/LockSupport.java:369)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionNode.block(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:520)
	at java.util.concurrent.ForkJoinPool.unmanagedBlock(java.base@25.0.4.1/ForkJoinPool.java:4364)
	at java.util.concurrent.ForkJoinPool.managedBlock(java.base@25.0.4.1/ForkJoinPool.java:4310)
	at java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject.await(java.base@25.0.4.1/AbstractQueuedSynchronizer.java:1752)
	at java.util.concurrent.LinkedBlockingQueue.take(java.base@25.0.4.1/LinkedBlockingQueue.java:435)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:132)
	at org.apache.tomcat.util.threads.TaskQueue.take(TaskQueue.java:32)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.getTask(ThreadPoolExecutor.java:889)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:936)
	at org.apache.tomcat.util.threads.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:483)
	at org.apache.tomcat.util.threads.TaskThread$WrappingRunnable.run(TaskThread.java:74)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"http-nio-8080-Poller" #61 [44291] daemon prio=5 os_prio=31 cpu=0.86ms elapsed=21.01s tid=0x0000000b7e28d800 nid=44291 runnable  [0x0000000172942000]
   java.lang.Thread.State: RUNNABLE
	at sun.nio.ch.KQueue.poll(java.base@25.0.4.1/Native Method)
	at sun.nio.ch.KQueueSelectorImpl.doSelect(java.base@25.0.4.1/KQueueSelectorImpl.java:121)
	at sun.nio.ch.SelectorImpl.lockAndDoSelect(java.base@25.0.4.1/SelectorImpl.java:130)
	- locked <0x0000000501b9b560> (a sun.nio.ch.Util$2)
	- locked <0x0000000501b9b508> (a sun.nio.ch.KQueueSelectorImpl)
	at sun.nio.ch.SelectorImpl.select(java.base@25.0.4.1/SelectorImpl.java:142)
	at org.apache.tomcat.util.net.NioEndpoint$Poller.run(NioEndpoint.java:912)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"http-nio-8080-Acceptor" #62 [64771] daemon prio=5 os_prio=31 cpu=0.18ms elapsed=21.01s tid=0x0000000b7e28f800 nid=64771 runnable  [0x0000000172b4e000]
   java.lang.Thread.State: RUNNABLE
	at sun.nio.ch.Net.accept(java.base@25.0.4.1/Native Method)
	at sun.nio.ch.ServerSocketChannelImpl.implAccept(java.base@25.0.4.1/ServerSocketChannelImpl.java:424)
	at sun.nio.ch.ServerSocketChannelImpl.accept(java.base@25.0.4.1/ServerSocketChannelImpl.java:391)
	at org.apache.tomcat.util.net.NioEndpoint.serverSocketAccept(NioEndpoint.java:626)
	at org.apache.tomcat.util.net.NioEndpoint.serverSocketAccept(NioEndpoint.java:71)
	at org.apache.tomcat.util.net.Acceptor.run(Acceptor.java:145)
	at java.lang.Thread.runWith(java.base@25.0.4.1/Thread.java:1487)
	at java.lang.Thread.run(java.base@25.0.4.1/Thread.java:1474)

"HttpClient-3-SelectorManager" #67 [32779] daemon prio=5 os_prio=31 cpu=0.28ms elapsed=19.93s tid=0x0000000b7d361800 nid=32779 runnable  [0x000000016fa2e000]
   java.lang.Thread.State: RUNNABLE
	at sun.nio.ch.KQueue.poll(java.base@25.0.4.1/Native Method)
	at sun.nio.ch.KQueueSelectorImpl.doSelect(java.base@25.0.4.1/KQueueSelectorImpl.java:121)
	at sun.nio.ch.SelectorImpl.lockAndDoSelect(java.base@25.0.4.1/SelectorImpl.java:130)
	- locked <0x0000000501f78ab8> (a sun.nio.ch.Util$2)
	- locked <0x0000000501f78a60> (a sun.nio.ch.KQueueSelectorImpl)
	at sun.nio.ch.SelectorImpl.select(java.base@25.0.4.1/SelectorImpl.java:142)
	at jdk.internal.net.http.HttpClientImpl$SelectorManager.run(java.net.http@25.0.4.1/HttpClientImpl.java:1338)

"HttpClient-7-SelectorManager" #68 [64259] daemon prio=5 os_prio=31 cpu=0.36ms elapsed=19.22s tid=0x0000000b7d2da000 nid=64259 runnable  [0x0000000172d5a000]
   java.lang.Thread.State: RUNNABLE
	at sun.nio.ch.KQueue.poll(java.base@25.0.4.1/Native Method)
	at sun.nio.ch.KQueueSelectorImpl.doSelect(java.base@25.0.4.1/KQueueSelectorImpl.java:121)
	at sun.nio.ch.SelectorImpl.lockAndDoSelect(java.base@25.0.4.1/SelectorImpl.java:130)
	- locked <0x0000000501f8b1e8> (a sun.nio.ch.Util$2)
	- locked <0x0000000501f8b190> (a sun.nio.ch.KQueueSelectorImpl)
	at sun.nio.ch.SelectorImpl.select(java.base@25.0.4.1/SelectorImpl.java:142)
	at jdk.internal.net.http.HttpClientImpl$SelectorManager.run(java.net.http@25.0.4.1/HttpClientImpl.java:1338)

"GC Thread#3" os_prio=31 cpu=98.21ms elapsed=21.64s tid=0x0000000b7d3d4f00 nid=34051 runnable  

"GC Thread#2" os_prio=31 cpu=94.42ms elapsed=21.64s tid=0x0000000b7d3d4a00 nid=33795 runnable  

"GC Thread#1" os_prio=31 cpu=94.61ms elapsed=21.64s tid=0x0000000b7d3d4500 nid=33283 runnable  

"VM Thread" os_prio=31 cpu=68.79ms elapsed=21.79s tid=0x0000000b7d0c1800 nid=20227 runnable  

"VM Periodic Task Thread" os_prio=31 cpu=0.39ms elapsed=21.79s tid=0x0000000b7d0c1400 nid=17159 waiting on condition  

"G1 Service" os_prio=31 cpu=11.11ms elapsed=21.80s tid=0x0000000b7d0bc500 nid=16899 runnable  

"G1 Refine#0" os_prio=31 cpu=15.51ms elapsed=21.80s tid=0x0000000b7d0bc000 nid=16643 runnable  

"G1 Conc#0" os_prio=31 cpu=12.99ms elapsed=21.80s tid=0x0000000102ad19f0 nid=16387 runnable  

"G1 Main Marker" os_prio=31 cpu=0.19ms elapsed=21.80s tid=0x0000000102ad0ed0 nid=14083 runnable  

"GC Thread#0" os_prio=31 cpu=96.57ms elapsed=21.80s tid=0x0000000102acfe30 nid=13571 runnable  

JNI global refs: 13, weak refs: 0

Heap
 garbage-first heap   total reserved 12582912K, committed 737280K, used 86123K [0x0000000500000000, 0x0000000800000000)
  region size 8192K, 9 young (73728K), 1 survivors (8192K)
 Metaspace       used 35787K, committed 36288K, reserved 1114112K
  class space    used 4636K, committed 4864K, reserved 1048576K
```
</details>

The constrained environment, and use of `-XX:ActiveProcessorCount` to simulate that, was news to me. Coupled with the use of virtual threads, it suggests that the problem's at least related to the capacity of the fork-join pool. There are some similarities with [this problem](https://netflixtechblog.com/java-21-virtual-threads-dude-wheres-my-lock-3052540e231d) that was discussed on the Netflix tech blog.

I'm not sure exactly where we go from here, but I am increasingly convinced that changing the locking model in `NestedJarFile` cannot be justified given that this isn't a Boot-specific problem.

## pwflamy 2026-09-16T18:03:58Z
Hi. I’d like to share an observation from an issue that I find quite similar to this one.

**Used versions**
Spring Boot 4.0.5
OpenJDK 64-Bit Server VM (25.0.4+7-LTS mixed mode, sharing)

Not long ago, one of our pods was unable to pass the readiness probe for more than 12 hours. The issue was caused by timeouts from the Spring Boot Actuator Health endpoint.

While investigating the container state, I found that the application had started successfully, but then became stuck and was no longer doing any useful work. I took a thread dump, and it looks very similar to the example from the first message. These are not complete dumps, as I removed some of the information.
[thread-dump-prod.json](https://github.com/user-attachments/files/32300935/thread-dump-prod.json)
[thread-print-prod.txt](https://github.com/user-attachments/files/32300937/thread-print-prod.txt)

One thing that immediately stands out is the blocked `http-nio-7979-Acceptor` thread, along with several others. The most interesting threads, in my opinion, are those with names `business-vthread-4`, `scheduling-1`, and `business-vthread-1`. 

Threads `business-vthread-4` and `scheduling-1` are virtual threads that appear to be pinned to their carrier threads. In our production environment, we only have two carrier threads, and both of them are blocked by virtual threads because of `UrlNestedJarFile`. At the same time, thread `business-vthread-1` holds this lock. Although its state is RUNNABLE, it did not make any progress for more than 30 minutes.

This led me to a theory that I cannot confirm with 100% certainty, because I do not have evidence explaining why thread `business-vthread-1` stopped making progress inside `FileAccess.ensureOpen()`. However, I assume that while it was executing this method, another thread acquired `FileAccess.lock`, causing thread `business-vthread-1` to unmount from its carrier thread.

The problem then occurred when threads `business-vthread-4` and `scheduling-1` started executing. They encountered the lock in `UrlNestedJarFile.hasEntry()`, and because both threads were performing class loading, they became pinned to their carrier threads.

I prepared a small example (not a spring boot application) that demonstrates how this particular sequence of events can occur.
https://github.com/pwflamy/springboot-nestedjar-locking 

## icikle 2026-09-17T05:47:11Z
@wilkinsona Thanks for the link to the Medium article - I'll have a more thorough read but I have also been increasingly thinking that the synchronization isn't the issue per se - but does contribute to it when hasEntry is hit hard (the CPU throttling was intended to make this manifest as a hang rather than a slowdown). The article is pre JDK 25 which has reduced the pinning issues with VTs but doesn't seem to have made them bulletproof.

The change I proposed in my PR to hasEntry (and I understand the reservations) does touch more than I'd like. Locally I added some instrumentation into the NestedJarFile to get a better idea of its usage. On this sample application I found that on start up (on my PR branch where the hasEntry isn't synchronized) there are roughly 60,000 hasEntry calls before it hangs - 2000 of these result in a true response and 58,000 in a false response. Of the 2,000 I didn't monitor how many hit the fast path exit (which can only exit true) versus entering into searching the jar. The hot path of each hasEntry call can hit multiple separate synchronized blocks depending on the jar packaging resulting in a lot of monitor activity.

Given this a more appropriate enhancement may be improving the exit path so it can bail early but this is also not a trivial task to do well.

## jvalkeal 2026-09-19T16:08:01Z
In our system we've only seen this issue once. Can't share a thread dump but it had 11 threads deadlocked(two were related to virtual threads with class loading, everyone was waiting same object from boot).

Actuator endpoints were still working and reporting healty state, in those 11 deadlocked threads was a discovery client which then failed to call home to eureka which then eventually evicted that node.

I did my own experiment loosely based on @icikle code using plain java(no spring). I pushed those into my repo https://github.com/jvalkeal/vt-starvation.

Not really sure if my code is false positive, but it surely shown issues with FJP starvation with virtual threads. Similar concept with platform threads looks to be just fine.

## cdesmetz 2026-12-13T21:10:55Z
## Similar issue observed in production with Spring Boot 4.2.0 and Java 25.0.5.1

Hello,

I have experienced a similar application freeze twice in production with virtual threads enabled. The latest occurrence was on December 13, 2026.

### Environment

- Spring Boot: 4.2.0
- Java: 25.0.5.1
- Spring MVC with embedded Tomcat
- Spring Security
- Jackson
- PostgreSQL 17.10
- Docker running on a Linux VPS
- Application packaged as an executable JAR (`java -jar`)
- Virtual threads enabled (`spring.threads.virtual.enabled=true`)

### Observed behavior

The application starts successfully and works normally before becoming completely unresponsive.

During the incident:

- The JVM remains running.
- CPU usage is approximately 0.13%.
- Memory usage is approximately 328 MiB.
- PostgreSQL remains healthy.
- TCP connections to the HTTP port are successfully established, but no HTTP response is returned.
- No significant exception is reported in the application logs.

The issue occurs during normal application usage, not during startup.

### Thread dump analysis

A thread dump was obtained using SIGQUIT before restarting the container.

Only two carrier threads were visible in the virtual thread scheduler, and both appeared to be blocked.

**Carrier thread 1:**

```
"ForkJoinPool-1-worker-9"
   Carrying virtual thread #300
   ...
   Mounted virtual thread #300
    at org.springframework.boot.loader.jar.NestedJarFile.getContentEntry(NestedJarFile.java:283)
    - waiting to lock <0x00000000c7ebacc0> (a org.springframework.boot.loader.net.protocol.jar.UrlNestedJarFile)
    at org.springframework.boot.loader.jar.NestedJarFile.getNestedJarEntry(NestedJarFile.java:253)
    at org.springframework.boot.loader.jar.NestedJarFile.getJarEntry(NestedJarFile.java:218)
    at org.springframework.boot.loader.net.protocol.jar.JarUrlClassLoader$NestedOnlyOptimizedLoader.findClass(JarUrlClassLoader.java:301)
    at org.springframework.boot.loader.net.protocol.jar.JarUrlClassLoader.findClass(JarUrlClassLoader.java:110)
    at java.lang.ClassLoader.loadClass(java.base@25.0.5.1/Unknown Source)
    ...
    at com.fasterxml.jackson.databind.cfg.ConstructorDetector.<clinit>(ConstructorDetector.java:80)
    at com.fasterxml.jackson.databind.SerializationConfig.getConstructorDetector(SerializationConfig.java:940)
```

**Carrier thread 2:**

```
"ForkJoinPool-1-worker-10"
   Carrying virtual thread #299
   ...
   Mounted virtual thread #299
    at com.fasterxml.jackson.databind.SerializationConfig.getConstructorDetector(SerializationConfig.java:940)
    - waiting on the Class initialization monitor for com.fasterxml.jackson.databind.cfg.ConstructorDetector
    at com.fasterxml.jackson.databind.introspect.POJOPropertiesCollector._addExplicitlyAnnotatedCreators(POJOPropertiesCollector.java:928)
    at com.fasterxml.jackson.databind.introspect.POJOPropertiesCollector._addCreators(POJOPropertiesCollector.java:745)
    at com.fasterxml.jackson.databind.introspect.POJOPropertiesCollector.collectAll(POJOPropertiesCollector.java:465)
```

The owner of the `UrlNestedJarFile` monitor could not be identified in the SIGQUIT thread dump.

This appears consistent with carrier thread starvation involving class loading and class initialization. However, I cannot confirm the exact root cause or whether it originates in Spring Boot or the JVM.

### Workaround

I disabled virtual threads:

```yaml
spring:
  threads:
    virtual:
      enabled: false
```

The application became operational again after recreating the Docker container. I will keep virtual threads disabled in production for now. Long-term effectiveness of this workaround has not yet been established.

### Additional information

Unfortunately, `jcmd` was not available in the production Docker image, so I could not collect a dedicated virtual thread dump or scheduler statistics.

I do not currently have a minimal reproducible example.

I wanted to share these findings because the issue appears to persist with newer versions of both Spring Boot and Java, and causes a complete application outage even without heavy CPU or memory usage.

Please let me know if additional diagnostic information would be useful.

Thank you for your work on Spring Boot.

## louis-belleville 2026-12-15T23:41:07Z
Also had similar issues occur after upgrading to Spring 4.2.0 (twice in dev and twice in production). Hadn't seen it before on Spring 4.1.0

**Environment**

Spring Boot 4.2.0
Temurin 25.0.5.1
executable jar
spring.threads.virtual.enabled=true
Tomcat
2 vCPUs (2 carriers)
Java agent attached

The dumps come from jcmd <pid> Thread.dump_to_file, which includes unmounted virtual threads (unlike jstack and SIGQUIT I believe). Didn't have it in json format to confirm which virtual threads have what carriers but in this case it can be inferred.

**Dump 1**

Lock holder: RUNNABLE virtual thread. Since the carriers are BLOCKED it shouldn't be mounted

```
  #137 "tomcat-handler-10" virtual RUNNABLE
      at org.springframework.boot.loader.zip.FileDataBlock$FileAccess.ensureOpen(FileDataBlock.java:270)
      …
      at org.springframework.boot.loader.jar.NestedJarFile.hasEntry(NestedJarFile.java:242)
      - locked <org.springframework.boot.loader.net.protocol.jar.UrlNestedJarFile@5d436c47>
      at org.springframework.boot.loader.net.protocol.jar.JarUrlClassLoader$NestedOnlyOptimizedLoader.createResource(JarUrlClassLoader.java:342)
      …
      at org.springframework.core.io.ClassPathResource.getInputStream(ClassPathResource.java:206)
      …
      at org.springframework.context.support.ReloadableResourceBundleMessageSource.loadProperties(ReloadableResourceBundleMessageSource.java:591)
```

Both carriers are BLOCKED:

```
  #104 "ForkJoinPool-1-worker-1" BLOCKED
      at java.base/jdk.internal.vm.Continuation.run(Continuation.java:254)
  #106 "ForkJoinPool-1-worker-2" BLOCKED
      at java.base/jdk.internal.vm.Continuation.run(Continuation.java:254)
```

The only two BLOCKED virtual threads that can't unmount are in class loads the JVM started itself:

```
  #135 "tomcat-handler-8" virtual BLOCKED
      at org.springframework.boot.loader.jar.NestedJarFile.getContentEntry(NestedJarFile.java:283)
      - waiting to lock <org.springframework.boot.loader.net.protocol.jar.UrlNestedJarFile@5d436c47>
      …
      at java.base/java.lang.ClassLoader.loadClass(ClassLoader.java:490)
      at org.springframework.retry.support.RetryTemplate.builder(RetryTemplate.java:111)

  #138 "tomcat-handler-11" virtual BLOCKED
      at org.springframework.boot.loader.jar.NestedJarFile.getContentEntry(NestedJarFile.java:283)
      - waiting to lock <org.springframework.boot.loader.net.protocol.jar.UrlNestedJarFile@5d436c47>
      …
      at java.base/java.lang.ClassLoader.loadClass(ClassLoader.java:490)
      at org.springframework.web.servlet.mvc.method.annotation.ReactiveTypeHandler.handleValue(ReactiveTypeHandler.java:190)
```

**Dump 2** (a separate pod in production)

  Same pattern, but the lock is the ConcurrentHashMap bin lock in JarUrlClassLoader.connect. The holder is again an unmounted RUNNABLE virtual thread in ReloadableResourceBundleMessageSource:

```
  #140 "tomcat-handler-11" virtual RUNNABLE
      at org.springframework.boot.loader.net.protocol.jar.JarUrlClassLoader$Connection.open(JarUrlClassLoader.java:453)
      at org.springframework.boot.loader.net.protocol.jar.JarUrlClassLoader.lambda$connect$0(JarUrlClassLoader.java:226)
      at java.base/java.util.concurrent.ConcurrentHashMap.compute(ConcurrentHashMap.java:1956)
      - locked <java.util.concurrent.ConcurrentHashMap$Node@47fe7cb2>
      …
      at org.springframework.context.support.ReloadableResourceBundleMessageSource.resolveResource(ReloadableResourceBundleMessageSource.java:574)
```

  Both carriers are BLOCKED. The two pinned waiters are:
  - a class load the JVM started (DefaultRestClient$DefaultRequestBodyUriSpec.retrieve:528)
  - a thread inside ClassLoader.defineClass1 (Native Method), where a Java agent's class transformer calls getResource




