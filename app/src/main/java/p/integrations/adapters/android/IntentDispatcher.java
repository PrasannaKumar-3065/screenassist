package p.integrations.adapters.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Looper;

import p.integrations.api.ActionResult;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** The single Android launch boundary for validated integration adapters. */
public final class IntentDispatcher {
    private final Activity activity;
    public IntentDispatcher(Activity activity) { this.activity = activity; }

    public ActionResult dispatch(Intent intent, String chooserTitle) {
        return dispatch(intent, chooserTitle, true);
    }

    public ActionResult dispatch(Intent intent, String chooserTitle, boolean useChooser) {
        try {
            Intent chooser = createHandoffIntent(intent, chooserTitle, useChooser);
            logAttachmentHandoff(intent, chooser);
            Runnable start = () -> activity.startActivity(chooser);
            if (Looper.myLooper() == Looper.getMainLooper()) start.run();
            else {
                FutureTask<Void> task = new FutureTask<>(() -> { start.run(); return null; });
                activity.runOnUiThread(task);
                try { task.get(10, TimeUnit.SECONDS); }
                catch (TimeoutException e) { task.cancel(false); throw e; }
            }
            return ActionResult.of(ActionResult.Status.HANDED_OFF,
                    useChooser ? "Opened the Android chooser. ScreenAgent cannot tell whether the receiving app completed an action."
                            : "Opened the selected app. ScreenAgent cannot tell whether it completed an action.");
        } catch (ActivityNotFoundException | SecurityException e) {
            return ActionResult.of(ActionResult.Status.UNAVAILABLE,
                    "No compatible app could open this request. Try another installed app or review the selected content.");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof ActivityNotFoundException || cause instanceof SecurityException)
                return ActionResult.of(ActionResult.Status.UNAVAILABLE, "No compatible app could open this request.");
            return ActionResult.of(ActionResult.Status.FAILED, "Android could not open the selected app safely.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ActionResult.of(ActionResult.Status.CANCELLED, "Opening the Android app was interrupted.");
        } catch (TimeoutException e) {
            return ActionResult.of(ActionResult.Status.FAILED, "Android did not respond to the app launch request.");
        } catch (RuntimeException e) {
            return ActionResult.of(ActionResult.Status.FAILED, "Android could not open the selected app safely.");
        }
    }

    public static Intent createHandoffIntent(Intent intent, String chooserTitle, boolean useChooser) {
        Intent handoff = useChooser ? Intent.createChooser(intent, chooserTitle) : intent;
        if (useChooser && (intent.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0) {
            handoff.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            handoff.setClipData(intent.getClipData());
        }
        return handoff;
    }

    private void logAttachmentHandoff(Intent target, Intent handoff) {
        if ((activity.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0
                || (target.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0) return;
        Object stream = target.getParcelableExtra(Intent.EXTRA_STREAM);
        int streamCount = stream instanceof java.util.ArrayList<?> ? ((java.util.ArrayList<?>) stream).size()
                : stream instanceof android.net.Uri ? 1 : 0;
        int clipCount = target.getClipData() == null ? 0 : target.getClipData().getItemCount();
        android.util.Log.d("AttachmentHandoff", "action=" + target.getAction() + " mime=" + target.getType()
                + " streamCount=" + streamCount + " clipCount=" + clipCount
                + " readGrant=" + ((handoff.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0));
    }
}
