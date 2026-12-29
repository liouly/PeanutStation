package dev.peanuts.app;

/**
 * Three-way save decision for cloud sync, on the JVM (CloudDecisionJvmTest). Mirrors engine/host/save_sync.c's ss_decide
 * (local, base, remote content hashes), except that a real conflict is never settled by a timestamp here: the player
 * sees both saves and chooses which side wins.
 *
 * <ul>
 * <li>no local and no remote: KEEP (nothing to sync)</li>
 * <li>one side only: PUSH or PULL the present side</li>
 * <li>equal content: KEEP</li>
 * <li>local equals base (unchanged since the last sync) and remote differs: PULL</li>
 * <li>remote equals base (unchanged since the last sync) and local differs: PUSH</li>
 * <li>both sides changed from base and differ from each other: CONFLICT</li>
 * </ul>
 *
 * When there is no base (first sync of an existing pair), equal content is KEEP and different content is CONFLICT:
 * neither side is known to be the descendant of the other, so neither is overwritten silently.
 */
public final class CloudDecision {
    public enum Action { KEEP, PUSH, PULL, CONFLICT }

    /** The bulk selection and startup share the same safe actions. Exit can only publish progress. */
    public static boolean automatic(Action action, boolean afterGame) {
        return action == Action.PUSH || (!afterGame && action == Action.PULL);
    }
    /** The five states a game row shows on the cloud saves page */
    public enum StateKind { NOT_SYNCED, SYNCED, UPDATED, CONFLICT, FAILED }

    private CloudDecision() {}

    /**
     * Maps a read-only check to one of the five UI states. A save present on only one side (including a cloud save
     * deleted by the player) is NOT_SYNCED, never UPDATED: there is nothing to compare against.
     */
    public static StateKind state(boolean failed, boolean checkPending, boolean hasLocal, boolean hasRemote,
                                  boolean hasBase, Action action) {
        if (failed) return StateKind.FAILED;
        if (checkPending) return StateKind.UPDATED;
        if (!hasLocal || !hasRemote) return StateKind.NOT_SYNCED;
        if (!hasBase && action != Action.KEEP) return StateKind.CONFLICT;
        switch (action) {
            case CONFLICT: return StateKind.CONFLICT;
            case PUSH:
            case PULL: return StateKind.UPDATED;
            default: return StateKind.SYNCED;
        }
    }

    public static Action decide(String local, String base, String remote) {
        boolean l = has(local), b = has(base), r = has(remote);
        if (!l && !r) return Action.KEEP;
        if (!r) return Action.PUSH;
        if (!l) return Action.PULL;
        if (local.equals(remote)) return Action.KEEP;
        if (b && local.equals(base)) return Action.PULL;
        if (b && remote.equals(base)) return Action.PUSH;
        return Action.CONFLICT;
    }

    private static boolean has(String s) { return s != null && !s.isEmpty(); }
}
