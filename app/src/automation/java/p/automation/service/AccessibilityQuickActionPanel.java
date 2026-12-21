package p.automation.service;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import p.automation.controller.AutomationSessionState;
import p.automation.workflow.AutomationTaskState;

/** Minimal service-owned session panel. Detailed node inspection remains in Screen Inspector. */
final class AccessibilityQuickActionPanel {
    interface Actions { void pauseOrResume(); void stop(); void close(); }
    private final Context context;
    private final WindowManager windowManager;
    private final Actions actions;
    private View root;
    private TextView status;
    private Button pauseButton;
    private boolean taskActive;
    private AutomationSessionState sessionState=AutomationSessionState.INACTIVE;
    private boolean paused;
    private AutomationTaskState taskState=AutomationTaskState.IDLE;
    private int operationsUsed;

    AccessibilityQuickActionPanel(Context context,Actions actions){this.context=context;this.actions=actions;windowManager=(WindowManager)context.getSystemService(Context.WINDOW_SERVICE);}
    boolean isShowing(){return root!=null;}

    void showActions(String appLabel,String packageName,AutomationSessionState state,boolean isPaused,
                     boolean buttonAvailable,boolean activeTask,AutomationTaskState currentTask,int used){
        taskActive=activeTask;sessionState=state;paused=isPaused;taskState=currentTask;operationsUsed=used;
        ensureRoot();LinearLayout body=(LinearLayout)((ScrollView)((LinearLayout)root).getChildAt(0)).getChildAt(0);body.removeAllViews();
        addText(body,"ScreenAgent Automation");
        addText(body,"Service: connected · Session: "+state.name());
        addText(body,"Current app: "+(appLabel==null||appLabel.isEmpty()?"Unknown app":appLabel)
                +(packageName==null||packageName.isEmpty()?"":" · "+packageName));
        addText(body,"Task: "+currentTask.name()+" · Operations: "+used+"/8");
        if(!buttonAvailable)addText(body,"Accessibility button is unavailable. Use ScreenAgent from its app to manage the session.");
        if(status==null){status=new TextView(context);status.setTextColor(Color.DKGRAY);body.addView(status);}
        updateLabels();
        LinearLayout pinned=(LinearLayout)((LinearLayout)root).getChildAt(1);pinned.removeAllViews();
        pauseButton=addPinned(pinned,paused?"Resume":"Pause",actions::pauseOrResume,activeTask);
        addPinned(pinned,"Stop",actions::stop,state==AutomationSessionState.READY||state==AutomationSessionState.PAUSED);
        addPinned(pinned,"Close",actions::close,true);
    }

    void updateSession(AutomationSessionState state,boolean isPaused,boolean activeTask,AutomationTaskState currentTask,int used){
        sessionState=state;paused=isPaused;taskActive=activeTask;taskState=currentTask;operationsUsed=used;updateLabels();
        if(pauseButton!=null){pauseButton.setText(paused?"Resume":"Pause");pauseButton.setEnabled(taskActive);}
    }
    void showMessage(String message,AutomationSessionState state,boolean isPaused){
        if(!isShowing())return;
        LinearLayout body=(LinearLayout)((ScrollView)((LinearLayout)root).getChildAt(0)).getChildAt(0);body.removeAllViews();
        addText(body,message);addText(body,"Session: "+state.name()+" · Task: "+taskState.name()+" · Operations: "+operationsUsed+"/8");
        updatePinned(state,isPaused);
    }
    void dismiss(){View previous=root;root=null;status=null;pauseButton=null;if(previous!=null)try{windowManager.removeView(previous);}catch(IllegalArgumentException ignored){/* Already detached by Android. */}}

    private void ensureRoot(){
        if(root!=null)return;
        LinearLayout panel=new LinearLayout(context);panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background=new GradientDrawable();background.setColor(Color.WHITE);background.setCornerRadius(dp(12));background.setStroke(dp(1),0xff607d8b);panel.setBackground(background);panel.setElevation(dp(8));panel.setPadding(dp(12),dp(10),dp(12),dp(10));panel.setFocusable(true);panel.setFocusableInTouchMode(true);
        panel.setOnKeyListener((v,keyCode,event)->{if(keyCode==KeyEvent.KEYCODE_BACK&&event.getAction()==KeyEvent.ACTION_UP){actions.close();return true;}return false;});
        panel.setOnTouchListener((v,event)->{if(event.getAction()==android.view.MotionEvent.ACTION_OUTSIDE){actions.close();return true;}return false;});
        ScrollView scroll=new ScrollView(context);LinearLayout body=new LinearLayout(context);body.setOrientation(LinearLayout.VERTICAL);scroll.addView(body,new ScrollView.LayoutParams(-1,-2));panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout pinned=new LinearLayout(context);pinned.setOrientation(LinearLayout.HORIZONTAL);panel.addView(pinned,new LinearLayout.LayoutParams(-1,-2));root=panel;
        int displayWidth=context.getResources().getDisplayMetrics().widthPixels;int width=Math.min(dp(360),Math.max(dp(240),displayWidth-dp(24)));
        int displayHeight=context.getResources().getDisplayMetrics().heightPixels;int maxHeight=Math.max(dp(240),Math.min(displayHeight-dp(96),displayHeight/2));
        WindowManager.LayoutParams params=new WindowManager.LayoutParams(width,maxHeight,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.END;params.x=dp(12);params.y=dp(70);
        try{windowManager.addView(panel,params);panel.requestFocus();}catch(RuntimeException failure){root=null;throw failure;}
    }
    private void updateLabels(){if(status!=null)status.setText("Session "+sessionState.name()+" · Task "+taskState.name()+" · "+operationsUsed+"/8 operations");if(pauseButton!=null){pauseButton.setText(paused?"Resume":"Pause");pauseButton.setEnabled(taskActive);}}
    private void updatePinned(AutomationSessionState state,boolean isPaused){LinearLayout pinned=(LinearLayout)((LinearLayout)root).getChildAt(1);pinned.removeAllViews();pauseButton=addPinned(pinned,isPaused?"Resume":"Pause",actions::pauseOrResume,taskActive);addPinned(pinned,"Stop",actions::stop,state==AutomationSessionState.READY||state==AutomationSessionState.PAUSED);addPinned(pinned,"Close",actions::close,true);}
    private void addText(LinearLayout body,String text){TextView line=new TextView(context);line.setText(text);line.setTextColor(Color.DKGRAY);line.setTextSize(14);line.setPadding(0,dp(5),0,dp(5));body.addView(line);}
    private Button addPinned(LinearLayout row,String label,Runnable action,boolean enabled){Button button=new Button(context);button.setText(label);button.setMinHeight(dp(48));button.setEnabled(enabled);button.setOnClickListener(v->action.run());row.addView(button,new LinearLayout.LayoutParams(0,-2,1));return button;}
    private int dp(int value){return(int)(value*context.getResources().getDisplayMetrics().density+.5f);}
}
