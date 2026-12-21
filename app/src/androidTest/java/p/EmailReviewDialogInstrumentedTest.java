package p;

import static org.junit.Assert.*;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import p.documents.DocumentRecord;
import p.documents.DocumentRepository;
import p.integrations.api.ActionRequest;

@RunWith(AndroidJUnit4.class)
public final class EmailReviewDialogInstrumentedTest {
    @Test public void shortBodyShowsFixedHeaderAndActionBar() {
        AtomicBoolean cancelled=new AtomicBoolean(false), reviewed=new AtomicBoolean(false);
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                activity.showStructuredEmailProposal(emailRequest("Hello, this is a short email body.",false,Collections.emptyList()),(args,cancel)->{cancelled.set(cancel);reviewed.set(true);});
                Dialog dialog=activity.activeEmailReviewDialog;assertNotNull(dialog);assertTrue(dialog.isShowing());
                Button cancel=findButton(dialog.getWindow().getDecorView(),"CANCEL");
                Button open=findButton(dialog.getWindow().getDecorView(),"OPEN EMAIL APP");
                Button attachments=findButton(dialog.getWindow().getDecorView(),"SELECT ATTACHMENTS");
                assertNotNull(findText(dialog.getWindow().getDecorView(),"Review Gemini email proposal"));
                assertFalse(isDescendantOf(cancel,findScroll(dialog.getWindow().getDecorView())));
                assertFalse(isDescendantOf(open,findScroll(dialog.getWindow().getDecorView())));
                assertTrue(attachments.isShown());assertTrue(open.isShown());assertTrue(cancel.isShown());
                cancel.performClick();
            });
            assertTrue("cancel closes the proposal",reviewed.get());assertTrue("cancel reports cancellation",cancelled.get());
        }
    }

    @Test public void veryLongBodyScrollsWithoutMovingFixedActionsAndOpenKeepsFullBody() {
        String longBody=repeat("A long résumé-based message paragraph that remains editable and must not be truncated.\n\n",44);
        AtomicReference<String> reviewedBody=new AtomicReference<>();AtomicBoolean cancelled=new AtomicBoolean(true);
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                activity.showStructuredEmailProposal(emailRequest(longBody,false,Collections.emptyList()),(args,cancel)->{cancelled.set(cancel);reviewedBody.set(String.valueOf(args.get("body")));});
                Dialog dialog=activity.activeEmailReviewDialog;View decor=dialog.getWindow().getDecorView();
                ScrollView scroller=findScroll(decor);Button open=findButton(decor,"OPEN EMAIL APP");Button cancel=findButton(decor,"CANCEL");
                assertEquals(longBody.length(),findBody(decor).getText().length());
                int[] before=new int[2];open.getLocationOnScreen(before);
                scroller.fullScroll(View.FOCUS_DOWN);scroller.scrollTo(0,scroller.getChildAt(0).getHeight());
                int[] after=new int[2];open.getLocationOnScreen(after);
                assertEquals("footer stays at a fixed screen coordinate",before[1],after[1]);
                assertTrue(open.isShown());assertTrue(cancel.isShown());
                open.performClick();
            });
            assertFalse("open action is a reviewed non-cancelled handoff",cancelled.get());
            assertEquals("long body remains intact through review",longBody,reviewedBody.get());
        }
    }

    @Test public void multipleSelectedAttachmentsRemainVisibleAndCanBeRemovedAfterEditing() throws Exception {
        Context context=ApplicationProvider.getApplicationContext();DocumentRepository repository=new DocumentRepository(context);
        DocumentRecord first=repository.importDocument(new ByteArrayInputStream("First attachment test text.".getBytes(java.nio.charset.StandardCharsets.UTF_8)),"first-review-test.txt","text/plain",false,null);
        DocumentRecord second=repository.importDocument(new ByteArrayInputStream("Second attachment test text.".getBytes(java.nio.charset.StandardCharsets.UTF_8)),"second-review-test.txt","text/plain",false,null);
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->{
                activity.showStructuredEmailProposal(emailRequest("Body",true,Arrays.asList(first.id,second.id)),(args,cancel)->{});
                assertNotNull(activity.activeEmailContentScroll);assertEquals(Arrays.asList(first.id,second.id),activity.activeEmailAttachmentIds);
                EditText body=activity.activeEmailMessageBody;body.setText("Edited while the content pane is active.");
                assertEquals(Arrays.asList(first.id,second.id),activity.activeEmailAttachmentIds);
                activity.activeEmailContentScroll.fullScroll(View.FOCUS_DOWN);
            });
            waitForRemoveButtons(scenario,2);
            scenario.onActivity(activity->{
                View decor=activity.activeEmailReviewDialog.getWindow().getDecorView();
                assertTrue(findText(decor,first.displayName+" — ")!=null);assertTrue(findText(decor,second.displayName+" — ")!=null);
                Button remove=findButton(decor,"Remove");remove.performClick();
            });
            waitForRemoveButtons(scenario,1);
            scenario.onActivity(activity->{assertEquals(1,activity.activeEmailAttachmentIds.size());assertEquals(second.id,activity.activeEmailAttachmentIds.get(0));
                assertTrue(findButton(activity.activeEmailReviewDialog.getWindow().getDecorView(),"OPEN EMAIL APP").isShown());
            });
        } finally { repository.deleteDocument(first.id);repository.deleteDocument(second.id);repository.close(); }
    }

    @Test public void attachmentPickerPreservesSelectionWhenReopenedAndScrolling() throws Exception {
        Context context=ApplicationProvider.getApplicationContext();DocumentRepository repository=new DocumentRepository(context);
        DocumentRecord first=repository.importDocument(new ByteArrayInputStream("Picker test one.".getBytes(java.nio.charset.StandardCharsets.UTF_8)),"picker-one.txt","text/plain",false,null);
        DocumentRecord second=repository.importDocument(new ByteArrayInputStream("Picker test two.".getBytes(java.nio.charset.StandardCharsets.UTF_8)),"picker-two.txt","text/plain",false,null);
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->activity.showStructuredEmailProposal(emailRequest("Body",true,Collections.emptyList()),(args,cancel)->{}));
            scenario.onActivity(activity->findButton(activity.activeEmailReviewDialog.getWindow().getDecorView(),"SELECT ATTACHMENTS").performClick());
            waitForPicker(scenario);
            scenario.onActivity(activity->{
                AlertDialog picker=(AlertDialog)activity.activeEmailAttachmentPicker;
                clickPickerItem(picker,first.displayName);
                clickPickerItem(picker,second.displayName);
                picker.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            });
            waitForRemoveButtons(scenario,2);
            scenario.onActivity(activity->{
                assertEquals(2,activity.activeEmailAttachmentIds.size());
                activity.activeEmailContentScroll.fullScroll(View.FOCUS_DOWN);
                findBody(activity.activeEmailReviewDialog.getWindow().getDecorView()).setText("User-edited body");
                assertEquals(2,activity.activeEmailAttachmentIds.size());
                findButton(activity.activeEmailReviewDialog.getWindow().getDecorView(),"SELECT ATTACHMENTS").performClick();
            });
            waitForPicker(scenario);
            scenario.onActivity(activity->{AlertDialog picker=(AlertDialog)activity.activeEmailAttachmentPicker;
                assertPickerSelection(picker,first.displayName);assertPickerSelection(picker,second.displayName);
                activity.activeEmailReviewDialog.cancel();
            });
        } finally { repository.deleteDocument(first.id);repository.deleteDocument(second.id);repository.close(); }
    }

    @Test public void keyboardResizeKeepsCancelAndOpenInWindowAndCanHideAgain() {
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->activity.showStructuredEmailProposal(emailRequest(repeat("Long body line.\n",120),false,Collections.emptyList()),(args,cancel)->{}));
            AtomicReference<Dialog> dialogRef=new AtomicReference<>();AtomicReference<MainActivity> activityRef=new AtomicReference<>();
            scenario.onActivity(activity->{dialogRef.set(activity.activeEmailReviewDialog);activityRef.set(activity);});
            Dialog dialog=dialogRef.get();MainActivity activity=activityRef.get();
            int adjust=dialog.getWindow().getAttributes().softInputMode&android.view.WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST;
            assertEquals(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,adjust);
            EditText body=findBody(dialog.getWindow().getDecorView());
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withContentDescription("Editable email message body")).perform(androidx.test.espresso.action.ViewActions.click());
            waitForIme(dialog,true);
            assertTrue("footer controls remain attached while editing",activity.activeEmailCancelButton.isShown()&&activity.activeEmailOpenButton.isShown());
            WindowInsets withIme=dialog.getWindow().getDecorView().getRootWindowInsets();
            assertNotNull(withIme);assertTrue("IME became visible for the device test",withIme.isVisible(WindowInsets.Type.ime()));
            androidx.test.espresso.Espresso.closeSoftKeyboard();
            waitForIme(dialog,false);
            WindowInsets hidden=dialog.getWindow().getDecorView().getRootWindowInsets();assertNotNull(hidden);assertFalse(hidden.isVisible(WindowInsets.Type.ime()));
            assertTrue(activity.activeEmailCancelButton.isShown()&&activity.activeEmailOpenButton.isShown());
            activity.runOnUiThread(()->dialog.cancel());
        }
    }

    @Test public void androidBackCancelsPendingProposalWithoutOpenCallback() {
        AtomicBoolean callbackCalled=new AtomicBoolean(false),cancelled=new AtomicBoolean(false);
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(activity->activity.showStructuredEmailProposal(emailRequest("Body",false,Collections.emptyList()),(args,cancel)->{callbackCalled.set(true);cancelled.set(cancel);}));
            waitForDialogShowing(scenario);
            InstrumentationRegistry.getInstrumentation().getUiAutomation().performGlobalAction(
                    android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
            waitForCancellation(callbackCalled);
            assertTrue(callbackCalled.get());assertTrue(cancelled.get());
        }
    }

    private static ActionRequest emailRequest(String body,boolean attachmentRequested,List<String> ids){
        Map<String,Object> args=new LinkedHashMap<>();args.put("to",Collections.singletonList("review@example.test"));args.put("cc",Collections.emptyList());args.put("bcc",Collections.emptyList());args.put("subject","Reviewed subject");args.put("body",body);args.put("attachment_requested",attachmentRequested);args.put("attachment_hint",attachmentRequested?"résumé":"");args.put("document_ids",new ArrayList<>(ids));
        return ActionRequest.create(ActionRequest.CURRENT_SCHEMA_VERSION,"email.compose",args,Collections.emptyList());
    }
    private static String repeat(String value,int count){StringBuilder result=new StringBuilder(value.length()*count);for(int i=0;i<count;i++)result.append(value);return result.toString();}
    private static void assertPickerSelection(AlertDialog picker,String displayName){boolean found=false;for(int i=0;i<picker.getListView().getCount();i++){Object row=picker.getListView().getItemAtPosition(i);if(row!=null&&row.toString().startsWith(displayName+" — ")){found=true;assertTrue("selected document remains checked: "+displayName,picker.getListView().isItemChecked(i));}}assertTrue("selected document remains in the picker: "+displayName,found);}
    private static void clickPickerItem(AlertDialog picker,String displayName){for(int i=0;i<picker.getListView().getCount();i++){Object row=picker.getListView().getItemAtPosition(i);if(row!=null&&row.toString().startsWith(displayName+" — ")){View child=picker.getListView().getChildAt(i-picker.getListView().getFirstVisiblePosition());picker.getListView().performItemClick(child,i,picker.getListView().getItemIdAtPosition(i));return;}}fail("Attachment picker did not contain "+displayName);}
    private static void waitForIme(Dialog dialog,boolean visible){long limit=SystemClock.uptimeMillis()+5000;while(SystemClock.uptimeMillis()<limit){InstrumentationRegistry.getInstrumentation().waitForIdleSync();WindowInsets insets=dialog.getWindow().getDecorView().getRootWindowInsets();if(insets!=null&&insets.isVisible(WindowInsets.Type.ime())==visible)return;SystemClock.sleep(50);}fail("IME did not become "+(visible?"visible":"hidden"));}
    private static void waitForDialogShowing(ActivityScenario<MainActivity> scenario){long limit=SystemClock.uptimeMillis()+5000;while(SystemClock.uptimeMillis()<limit){AtomicBoolean showing=new AtomicBoolean();scenario.onActivity(activity->showing.set(activity.activeEmailReviewDialog!=null&&activity.activeEmailReviewDialog.isShowing()));if(showing.get())return;SystemClock.sleep(50);}fail("Email review dialog did not show");}
    private static void waitForCancellation(AtomicBoolean cancelled){long limit=SystemClock.uptimeMillis()+3000;while(SystemClock.uptimeMillis()<limit&&!cancelled.get()){InstrumentationRegistry.getInstrumentation().waitForIdleSync();SystemClock.sleep(50);}}
    private static Button findButton(View root,String text){if(root instanceof Button&&text.contentEquals(((Button)root).getText()))return (Button)root;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){Button found=findButton(group.getChildAt(i),text);if(found!=null)return found;}}return null;}
    private static TextView findText(View root,String text){if(root instanceof TextView&&((TextView)root).getText().toString().startsWith(text))return (TextView)root;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){TextView found=findText(group.getChildAt(i),text);if(found!=null)return found;}}return null;}
    private static EditText findBody(View root){CharSequence description=root.getContentDescription();if(root instanceof EditText&&description!=null&&"Editable email message body".contentEquals(description))return (EditText)root;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){EditText found=findBody(group.getChildAt(i));if(found!=null)return found;}}return null;}
    private static ScrollView findScroll(View root){if(root instanceof ScrollView)return (ScrollView)root;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){ScrollView found=findScroll(group.getChildAt(i));if(found!=null)return found;}}return null;}
    private static boolean isDescendantOf(View view,ViewGroup ancestor){for(android.view.ViewParent parent=view.getParent();parent!=null;parent=parent.getParent())if(parent==ancestor)return true;return false;}
    private static void waitForRemoveButtons(ActivityScenario<MainActivity> scenario,int count){long limit=SystemClock.uptimeMillis()+5000;while(SystemClock.uptimeMillis()<limit){AtomicInteger actual=new AtomicInteger();scenario.onActivity(activity->{if(activity.activeEmailReviewDialog!=null){Button b=findButton(activity.activeEmailReviewDialog.getWindow().getDecorView(),"Remove");if(b!=null){final int[] n={0};countButtons(activity.activeEmailReviewDialog.getWindow().getDecorView(),"Remove",n);actual.set(n[0]);}}});if(actual.get()==count)return;SystemClock.sleep(50);}fail("Expected "+count+" attachment remove controls");}
    private static void countButtons(View root,String label,int[] count){if(root instanceof Button&&label.contentEquals(((Button)root).getText()))count[0]++;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++)countButtons(group.getChildAt(i),label,count);}}
    private static void waitForPicker(ActivityScenario<MainActivity> scenario){long limit=SystemClock.uptimeMillis()+5000;while(SystemClock.uptimeMillis()<limit){AtomicBoolean showing=new AtomicBoolean();scenario.onActivity(activity->showing.set(activity.activeEmailAttachmentPicker!=null&&activity.activeEmailAttachmentPicker.isShowing()));if(showing.get())return;SystemClock.sleep(50);}fail("Attachment picker did not open");}
}
