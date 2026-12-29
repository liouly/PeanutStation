// PEANUTS: the three-way cloud save decision on the JVM (tests/test_cloud_sync.py); prints "ok <n>" or throws
package dev.peanuts.app;

public final class CloudDecisionJvmTest {
    private static int n;

    private static void eq(Object want, Object got) {
        n++;
        if (!String.valueOf(want).equals(String.valueOf(got))) throw new AssertionError("\nwant: " + want + "\n got: " + got);
    }

    public static void main(String[] a) {
        String base = "b", local = "l", remote = "r";
        // nothing on either side
        eq(CloudDecision.Action.KEEP, CloudDecision.decide(null, null, null));
        eq(CloudDecision.Action.KEEP, CloudDecision.decide("", "", ""));
        // one side only
        eq(CloudDecision.Action.PUSH, CloudDecision.decide(local, null, null));
        eq(CloudDecision.Action.PULL, CloudDecision.decide(null, null, remote));
        eq(CloudDecision.Action.PUSH, CloudDecision.decide(local, base, null));
        eq(CloudDecision.Action.PULL, CloudDecision.decide(null, base, remote));
        // same content
        eq(CloudDecision.Action.KEEP, CloudDecision.decide(base, base, base));
        eq(CloudDecision.Action.KEEP, CloudDecision.decide(local, null, local));
        // one side unchanged from the base, the other changed
        eq(CloudDecision.Action.PULL, CloudDecision.decide(base, base, remote));
        eq(CloudDecision.Action.PUSH, CloudDecision.decide(local, base, base));
        eq(CloudDecision.Action.KEEP, CloudDecision.decide(local, base, local));
        // both changed: never settled by a timestamp, the player decides
        eq(CloudDecision.Action.CONFLICT, CloudDecision.decide(local, base, remote));
        eq(CloudDecision.Action.CONFLICT, CloudDecision.decide(local, null, remote));
        eq(CloudDecision.Action.CONFLICT, CloudDecision.decide(local, "other", remote));
        // the base is only trusted when it matches one of the two sides
        eq(CloudDecision.Action.CONFLICT, CloudDecision.decide(local, "other", base));

        // the five UI states
        eq(CloudDecision.StateKind.SYNCED, CloudDecision.state(false, false, true, true, false, CloudDecision.Action.KEEP));
        for (CloudDecision.Action action : CloudDecision.Action.values()) {
            eq(action == CloudDecision.Action.PUSH || action == CloudDecision.Action.PULL,
                    CloudDecision.automatic(action, false));
            eq(action == CloudDecision.Action.PUSH, CloudDecision.automatic(action, true));
        }
        eq(CloudDecision.StateKind.NOT_SYNCED, CloudDecision.state(false, false, true, false, true, CloudDecision.Action.PUSH));
        eq(CloudDecision.StateKind.NOT_SYNCED, CloudDecision.state(false, false, false, true, true, CloudDecision.Action.PULL));
        eq(CloudDecision.StateKind.NOT_SYNCED, CloudDecision.state(false, false, true, false, false, CloudDecision.Action.PUSH));
        eq(CloudDecision.StateKind.SYNCED, CloudDecision.state(false, false, true, true, true, CloudDecision.Action.KEEP));
        eq(CloudDecision.StateKind.UPDATED, CloudDecision.state(false, false, true, true, true, CloudDecision.Action.PUSH));
        eq(CloudDecision.StateKind.UPDATED, CloudDecision.state(false, false, true, true, true, CloudDecision.Action.PULL));
        eq(CloudDecision.StateKind.CONFLICT, CloudDecision.state(false, false, true, true, true, CloudDecision.Action.CONFLICT));
        eq(CloudDecision.StateKind.CONFLICT, CloudDecision.state(false, false, true, true, false, CloudDecision.Action.CONFLICT));
        eq(CloudDecision.StateKind.FAILED, CloudDecision.state(true, false, true, false, true, CloudDecision.Action.PUSH));
        eq(CloudDecision.StateKind.UPDATED, CloudDecision.state(false, true, true, true, true, CloudDecision.Action.KEEP));
    }
}
