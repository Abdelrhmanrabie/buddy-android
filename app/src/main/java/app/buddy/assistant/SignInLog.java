package app.buddy.assistant;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * What a sign-in that failed actually said, in full.
 *
 * A sign-in shows the agent's own words to the person (Account's tail: "Sign-in didn't finish. ..."), which is right on
 * the screen and useless for a bug report: three lines of a process nobody can see, and the reason is gone. So when the
 * process exits non-zero its whole output is kept in one file, where the Files screen shows the workspace and where it
 * can be taken out and sent.
 *
 * Three rules, each one a way this goes wrong:
 *
 * - **It never throws into the sign-in.** A diagnostic that breaks the thing it observes is worse than none: every
 *   step is inside a try/catch, and a failure is a log line.
 * - **It never keeps a secret.** The output can carry the OAuth link, and a link can carry a code or a token. Values of
 *   code, state, access_token, refresh_token and id_token are replaced before anything is written.
 * - **It never grows.** The last {@link #KEEP} files stay; the rest are deleted as the new one is written.
 *
 * Nothing here runs when the sign-in succeeds.
 */
final class SignInLog {

    /** Files kept: enough for the last few attempts, few enough not to fill the phone. */
    private static final int KEEP = 5;
    /** Where they live, in the workspace the Files screen shows. */
    private static final String DIR = "signin";
    private static final String TAG = "Buddy sign-in";

    /** The values of these parameters are replaced: a link's code is a credential while it lives. */
    private static final Pattern SECRET = Pattern.compile(
            "(?i)([?&;](?:code|state|access_token|refresh_token|id_token|code_verifier)=)[^&\\s\"']+");

    private SignInLog() {
    }

    /**
     * Writes one failed sign-in's output and answers its path, or null when it could not be written (never throws).
     * agent: "agy", "claude", ...; out: everything the process printed, stdout and stderr together; exit: its code.
     */
    static String write(Context c, String agent, String out, int exit) {
        try {
            File dir = new File(FilePlaces.work(c), DIR);
            if (!dir.isDirectory() && !dir.mkdirs()) return null;
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
            File file = new File(dir, "signin-" + agent + "-" + stamp + ".log");
            String body = "agent: " + agent + "\n"
                    + "exit: " + exit + "\n"
                    + "at: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(new Date()) + "\n"
                    + "buddy: " + BuildInfo.VERSION + " (" + BuildInfo.VERSION_CODE + ")\n"
                    + "android: " + Build.VERSION.RELEASE + " (sdk " + Build.VERSION.SDK_INT + ")\n"
                    + "device: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                    + "--- output ---\n"
                    + SECRET.matcher(out).replaceAll("$1[redacted]") + "\n";
            try (FileOutputStream f = new FileOutputStream(file)) {
                f.write(body.getBytes(StandardCharsets.UTF_8));
            }
            keep(dir);
            android.util.Log.w(TAG, "failed sign-in kept at " + file.getAbsolutePath());
            return file.getAbsolutePath();
        } catch (Throwable t) {
            android.util.Log.w(TAG, "could not keep the failed sign-in", t);
            return null;
        }
    }

    /** The newest [KEEP] stay: the oldest go, so a person trying again and again cannot fill the workspace. */
    private static void keep(File dir) {
        File[] all = dir.listFiles();
        if (all == null || all.length <= KEEP) return;
        Arrays.sort(all, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (int i = KEEP; i < all.length; i++) {
            //noinspection ResultOfMethodCallIgnored
            all[i].delete();
        }
    }
}
