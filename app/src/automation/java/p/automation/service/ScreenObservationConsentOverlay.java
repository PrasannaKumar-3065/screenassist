package p.automation.service;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Task-wide screen sharing consent. Touchable, but non-focusable so the target app stays foreground. */
final class ScreenObservationConsentOverlay {
    interface Actions { void allow(); void deny(); void stop(); }
    private final Context context;
    private final WindowManager windowManager;
    private View root;

    ScreenObservationConsentOverlay(Context context) {
        this.context=context;
        this.windowManager=(WindowManager)context.getSystemService(Context.WINDOW_SERVICE);
    }

    void show(String currentAppLabel,Actions actions) {
        if(root!=null)throw new IllegalStateException("Consent overlay is already showing.");
        LinearLayout card=new LinearLayout(context);card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16),dp(12),dp(16),dp(12));card.setElevation(dp(8));
        GradientDrawable background=new GradientDrawable();background.setColor(Color.WHITE);background.setCornerRadius(dp(14));background.setStroke(dp(1),0xff607d8b);card.setBackground(background);
        TextView title=new TextView(context);title.setText("Share screens for this task?");title.setTextColor(Color.BLACK);title.setTextSize(19);title.setTypeface(null,android.graphics.Typeface.BOLD);card.addView(title);
        TextView body=new TextView(context);body.setText("Visible accessibility text and descriptions from apps used in this task (starting with "+safeLabel(currentAppLabel)+") may be sent to Google Gemini. No screenshots are sent. Editable-field contents are excluded. Sensitive-content checks and redaction are applied, but redaction is best-effort and may miss sensitive values. Approval applies only to this task and expires when it ends.");body.setTextColor(Color.DKGRAY);body.setTextSize(14);body.setPadding(0,dp(8),0,dp(8));card.addView(body);
        LinearLayout actionsRow=new LinearLayout(context);actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        Button deny=button("Deny",actions::deny);actionsRow.addView(deny,new LinearLayout.LayoutParams(0,-2,1));
        Button allow=button("Allow",actions::allow);actionsRow.addView(allow,new LinearLayout.LayoutParams(0,-2,1));
        card.addView(actionsRow);
        Button stop=button("Stop automation task",actions::stop);card.addView(stop,new LinearLayout.LayoutParams(-1,-2));
        WindowManager.LayoutParams params=new WindowManager.LayoutParams(
                Math.min(dp(380),context.getResources().getDisplayMetrics().widthPixels-dp(24)),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;params.y=dp(72);
        root=card;
        try{windowManager.addView(card,params);}catch(RuntimeException failure){root=null;throw failure;}
    }

    void dismiss(){View view=root;root=null;if(view!=null)try{windowManager.removeView(view);}catch(IllegalArgumentException alreadyRemoved){/* System already detached the overlay. */}}
    static int requiredWindowFlags(){return WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;}
    static int requiredWindowType(){return WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;}
    private Button button(String text,Runnable action){Button button=new Button(context);button.setText(text);button.setMinHeight(dp(48));button.setOnClickListener(v->action.run());return button;}
    private String safeLabel(String value){if(value==null||value.trim().isEmpty())return "the current application";String clean=value.replaceAll("[\\p{Cntrl}]"," ").trim();return clean.length()>80?clean.substring(0,80):clean;}
    private int dp(int value){return(int)(value*context.getResources().getDisplayMetrics().density+.5f);}
}

