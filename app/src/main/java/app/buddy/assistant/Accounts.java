package app.buddy.assistant;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The accounts an agent can be signed in to: several to one CLI, each with its own directory in Buddy's Linux, its own
 * sign-in there, and a label the person typed.
 *
 * One program per agent, one account at a time: two accounts are two directories, so changing account is a redirect
 * (the variable, or the home, a run is given) and never a sign-out and a sign-in. Which account a chat ran on is the
 * chat's own business (see Sessions.Session.account); this class keeps only the list.
 *
 * The first account is the one that was there before accounts: id "" means the agent's own folder in Buddy's Linux
 * (/root/.claude, /root/.codex…), so an existing sign-in is an account from the start and nothing has to be signed in
 * again. The ones after it are a1, a2… in /root/.buddy/accounts/<agent>/<id>.
 *
 * Signed in is not kept here: it is read from the helper's own list (Prefs.signedAgents: "claude,claude@a1,…"), which
 * buddy-run writes from the accounts' own directories. One answer to "is this one signed in", not two that can disagree.
 */
final class Accounts {
    private Accounts() {
    }

    /** One account. id: letters and digits (it is a path and a command-line argument); label: the person's own word. */
    static final class Acc {
        final String id, label, email;
        final boolean signed;

        Acc(String id, String label, String email, boolean signed) {
            this.id = id;
            this.label = label;
            this.email = email;
            this.signed = signed;
        }

        /** Its folder in Buddy's Linux; "" for the agent's own, which needs no redirect. */
        String dir(String agent) {
            return Accounts.dir(agent, id);
        }

        /** What to call it: the label it was given, else the agent's name (the first account is just "Claude Code"). */
        String name(String agent) {
            return label.isEmpty() ? Account.nameOf(agent) : label;
        }
    }

    /** The account's folder in Buddy's Linux; "" (no redirect) for the agent's own. */
    static String dir(String agent, String id) {
        return id == null || id.isEmpty() ? "" : "/root/.buddy/accounts/" + agent + "/" + id;
    }

    /** The agent's accounts, the first being its own (id ""), whether or not any was added. */
    static List<Acc> of(Context c, String agent) {
        List<Acc> out = new ArrayList<>();
        String signed = Prefs.signedAgents(c);
        JSONArray found = signedAccounts(c);
        JSONArray a = json(Prefs.accounts(c, agent));
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id", "");
            if (id.isEmpty() || find(out, id) != null) continue;
            JSONObject row = row(found, agent, id);
            out.add(new Acc(id, o.optString("label", ""), row == null ? "" : row.optString("email", ""), row != null));
        }
        out.add(0, new Acc("", labelOf(c, agent), emailOf(c, agent), isSigned(signed, agent, "")));
        return out;
    }

    /** One of them, or null. */
    static Acc get(Context c, String agent, String id) {
        for (Acc a : of(c, agent)) if (a.id.equals(id == null ? "" : id)) return a;
        return null;
    }

    /**
     * The account a chat should use: the one it asks for while that one is still there, else the first signed in, else
     * the agent's own. Never null.
     */
    static Acc pick(Context c, String agent, String wanted) {
        List<Acc> all = of(c, agent);
        for (Acc a : all) if (a.id.equals(wanted == null ? "" : wanted)) return a;
        for (Acc a : all) if (a.signed) return a;
        return all.get(0);
    }

    /**
     * Its accounts' labels, as one line ("Work, Home"), when it has more than one; "" when the agent's own is the only
     * one there is, because then a label would say nothing the agent's name doesn't.
     */
    static String labels(Context c, String agent) {
        List<Acc> all = of(c, agent);
        if (all.size() < 2) return "";
        StringBuilder b = new StringBuilder();
        for (Acc a : all) {
            if (b.length() > 0) b.append(", ");
            b.append(a.name(agent));
        }
        return b.toString();
    }

    /** Is any of them signed in? (What "the agent is signed in" means now that there can be several.) */
    static boolean anySigned(Context c, String agent) {
        for (Acc a : of(c, agent)) if (a.signed) return true;
        return false;
    }

    /** Adds an account and answers its id; the caller signs it in. */
    static String add(Context c, String agent, String label) {
        JSONArray a = json(Prefs.accounts(c, agent));
        int n = 1;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            String id = o == null ? "" : o.optString("id", "");
            if (id.matches("a[0-9]{1,3}")) n = Math.max(n, Integer.parseInt(id.substring(1)) + 1);
        }
        String id = "a" + n;
        a.put(obj(id, label == null ? "" : label, ""));
        Prefs.setAccounts(c, agent, a.toString());
        return id;
    }

    static void rename(Context c, String agent, String id, String label) {
        JSONArray a = json(Prefs.accounts(c, agent));
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || !id.equals(o.optString("id", ""))) continue;
            try {
                o.put("label", label == null ? "" : label);
            } catch (Exception ignored) {
            }
            Prefs.setAccounts(c, agent, a.toString());
            return;
        }
        if (id.isEmpty()) { // (the agent's own: kept as an entry of its own, so it can carry a label too)
            a.put(obj("", label == null ? "" : label, ""));
            Prefs.setAccounts(c, agent, a.toString());
        }
    }

    /** Forgets one (its folder goes with it: see Account.remove, which deletes it in Buddy's Linux). */
    static void remove(Context c, String agent, String id) {
        JSONArray a = json(Prefs.accounts(c, agent)), keep = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || id.equals(o.optString("id", ""))) continue;
            keep.put(o);
        }
        Prefs.setAccounts(c, agent, keep.toString());
    }

    private static String labelOf(Context c, String agent) {
        JSONArray a = json(Prefs.accounts(c, agent));
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optString("id", "").isEmpty()) return o.optString("label", "");
        }
        return "";
    }

    private static String emailOf(Context c, String agent) {
        JSONArray a = json(Prefs.accounts(c, agent));
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optString("id", "").isEmpty()) return o.optString("email", "");
        }
        return "";
    }

    private static Acc find(List<Acc> all, String id) {
        for (Acc a : all) if (a.id.equals(id)) return a;
        return null;
    }

    /** The helper's row for one account of an agent ([agent, id, email]): there only when that account is signed in. */
    private static JSONObject row(JSONArray rows, String agent, String id) {
        for (int i = 0; i < rows.length(); i++) {
            JSONArray r = rows.optJSONArray(i);
            if (r == null || r.length() < 2) continue;
            if (!agent.equals(r.optString(0)) || !id.equals(r.optString(1))) continue;
            JSONObject o = new JSONObject();
            try {
                o.put("email", r.optString(2, ""));
            } catch (Exception ignored) {
            }
            return o;
        }
        return null;
    }

    /** The accounts the helper found signed in, one [agent, id, email] row each (Prefs.signedAccounts). */
    private static JSONArray signedAccounts(Context c) {
        return json(Prefs.signedAccounts(c));
    }

    /** Is this account in the helper's list? ("claude" is the agent's own, "claude@a1" one that was added.) */
    private static boolean isSigned(String list, String agent, String id) {
        if (list == null || list.isEmpty()) return false;
        String want = id.isEmpty() ? agent : agent + "@" + id;
        for (String s : list.split(",")) if (s.trim().equals(want)) return true;
        return false;
    }

    private static JSONArray json(String s) {
        try {
            return s == null || s.isEmpty() ? new JSONArray() : new JSONArray(s);
        } catch (Exception e) {
            return new JSONArray(); // (unreadable: the agent's own account alone, as before accounts existed)
        }
    }

    private static JSONObject obj(String id, String label, String email) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id).put("label", label).put("email", email);
        } catch (Exception ignored) {
        }
        return o;
    }
}
