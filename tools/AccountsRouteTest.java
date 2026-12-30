package app.buddy.assistant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Auto with accounts (issue #32): two accounts of one CLI are two routes, so a limit on one moves the message to the
 * other, marks that one alone, and is not tried twice for the same message. Pure Java, as AutoPlan and Limits are, so
 * tools/limits-test.sh can check it on a computer with no phone and no agent signed in.
 *
 * The routes here are built the way Auto builds them: the agent's own account keeps the key it always had ("claude"),
 * an account that was added carries its id ("claude@a1"), and each route carries that account.
 */
public final class AccountsRouteTest {
    private static int n, failed;

    public static void main(String[] args) {
        long now = 1_000_000L;
        List<AutoPlan.Route> routes = new ArrayList<>();
        routes.add(new AutoPlan.Route("claude", "claude", "claude", "", "Claude Code", true, false, ""));
        routes.add(new AutoPlan.Route("claude@a1", "claude", "claude", "", "Claude Code · Work", true, false, "a1"));

        // ---- a limit on the first account moves the message to the second, and marks only the first
        Map<String, AutoPlan.Mark> marks = new HashMap<>();
        Set<String> tried = new HashSet<>();
        AutoPlan.Outcome o = AutoPlan.afterLimit(routes, marks, tried, routes.get(0),
                new Limits.Limit(now + 60_000, true), now);
        check("a limit on one account switches", AutoPlan.Outcome.SWITCH, o.kind);
        check("to the other account", "claude@a1", o.to == null ? "(none)" : o.to.key);
        check("the account that hit it is marked", true, marks.containsKey("claude"));
        check("the other account is not marked", false, marks.containsKey("claude@a1"));
        check("the failed account was tried for this message", true, tried.contains("claude"));
        check("the route carries its account", "a1", routes.get(1).account);

        // ---- the same message never goes back to it, even once its time is up
        Map<String, AutoPlan.Mark> none = new HashMap<>();
        AutoPlan.Route again = AutoPlan.next(routes, none, tried, now + 120_000);
        check("not tried again in the same message", "claude@a1", again == null ? "(none)" : again.key);

        // ---- both accounts at their limit: the message waits for the one that comes back first
        tried.add("claude@a1");
        marks.put("claude@a1", new AutoPlan.Mark(now, now + 300_000, true));
        AutoPlan.Outcome wait = AutoPlan.afterLimit(routes, marks, tried, routes.get(1),
                new Limits.Limit(now + 300_000, true), now);
        check("both at their limit: a wait", AutoPlan.Outcome.WAIT, wait.kind);
        check("for the one back first", now + 60_000, wait.wakeAt);

        // ---- the next message: the chat stays on its own account while that one is free
        Map<String, AutoPlan.Mark> later = new HashMap<>();
        check("the chat keeps the account it answered on", "claude@a1",
                AutoPlan.start(routes, later, "claude@a1", now + 400_000).key);
        // (at 120 s the account it answered on is still cooling down and the other one is back: the message goes there)
        check("and moves off it while it is limited", "claude",
                AutoPlan.start(routes, marks, "claude@a1", now + 120_000).key);

        // ---- overloaded is not a limit: the account is passed over for this message and left unmarked
        Map<String, AutoPlan.Mark> busy = new HashMap<>();
        Set<String> once = new HashSet<>();
        AutoPlan.Outcome over = AutoPlan.afterLimit(routes, busy, once, routes.get(0), Limits.Limit.busy(), now);
        check("an overloaded account is passed over", AutoPlan.Outcome.SWITCH, over.kind);
        check("and not marked", false, busy.containsKey("claude"));

        // ---- an account that isn't set up is not a candidate at all
        List<AutoPlan.Route> one = new ArrayList<>();
        one.add(new AutoPlan.Route("claude", "claude", "claude", "", "Claude Code", true, false, ""));
        one.add(new AutoPlan.Route("claude@a2", "claude", "claude", "", "Claude Code · Home", false, false, "a2"));
        check("a signed-out account is never picked", "claude", AutoPlan.next(one, none, new HashSet<>(), now).key);

        System.out.println("accounts: " + n + " checks, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    private static void check(String what, Object want, Object got) {
        n++;
        if (want == null ? got == null : want.equals(got)) return;
        failed++;
        System.out.println("FAIL " + what + ": got " + got + ", expected " + want);
    }
}
