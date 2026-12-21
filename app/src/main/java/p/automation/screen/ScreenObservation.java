package p.automation.screen;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import p.automation.nodes.ScreenNode;

/** Stable, redacted and size-bounded DTO used only for one approved Gemini function response. */
public final class ScreenObservation {
    public enum Status { OBSERVED, UNAVAILABLE, SERVICE_UNAVAILABLE, NO_FOREGROUND_APP, STALE, DENIED, CONSENT_DENIED, OBSERVATION_TIMEOUT, OVERSIZED, SENSITIVE_SCREEN_BLOCKED, SERIALIZATION_ERROR, ERROR }
    public static final int MAX_SERIALIZED_BYTES = 24 * 1024;
    public final Status status;
    public final String packageName, applicationLabel;
    public final String sourceSessionId;
    public final long sourceGeneration, capturedAtMillis;
    private final JSONObject payload;

    private static final Pattern SENSITIVE_LABEL = Pattern.compile("(?i)\\b(password|passcode|one[ -]?time(?: password| code)?|otp|verification code|security code|authentication code|cvv|cvc|card number|bank account number|account number|account id|routing number|iban|social security|ssn|passport number|national id)\\b");
    private static final Pattern CARD = Pattern.compile("(?<!\\d)(?:\\d[ -]?){13,19}(?!\\d)");
    private static final Pattern OTP = Pattern.compile("(?<!\\d)\\d{4,8}(?!\\d)");
    private static final Pattern TOKEN = Pattern.compile("(?i)\\b(?:bearer\\s+)?[A-Za-z0-9_-]{28,}\\b");
    private static final Pattern EMAIL = Pattern.compile("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b");
    private static final Pattern PHONE = Pattern.compile("(?<![\\p{L}\\d])(?:\\+?\\d[\\d .()\\-]{6,}\\d)(?![\\p{L}\\d])");

    private ScreenObservation(Status status, String packageName, String applicationLabel, JSONObject payload) {
        this(status,packageName,applicationLabel,payload,"",-1,0);
    }
    private ScreenObservation(Status status, String packageName, String applicationLabel, JSONObject payload,
                              String sourceSessionId,long sourceGeneration,long capturedAtMillis) {
        this.status=status;this.packageName=packageName==null?"":packageName;
        this.applicationLabel=applicationLabel==null?"":applicationLabel;this.payload=payload;
        this.sourceSessionId=sourceSessionId==null?"":sourceSessionId;this.sourceGeneration=sourceGeneration;this.capturedAtMillis=capturedAtMillis;
    }

    public static ScreenObservation status(Status status, String packageName, String label) {
        JSONObject value=new JSONObject();
        try { value.put("status",status.name());if(packageName!=null&&!packageName.isEmpty())value.put("package_name",cap(packageName,200));if(label!=null&&!label.isEmpty())value.put("application_label",cap(label,200)); }
        catch(JSONException impossible){throw new IllegalStateException(impossible);}
        return new ScreenObservation(status,packageName,label,value);
    }

    public static ScreenObservation fromSnapshot(ScreenSnapshot snapshot, String expectedSession,
                                                  long expectedGeneration, String expectedPackage,
                                                  String applicationLabel, Set<String> excludedPackages,
                                                  String ownPackage, long nowMillis) {
        if(snapshot==null)return status(Status.UNAVAILABLE,expectedPackage,applicationLabel);
        String pkg=snapshot.activePackage;
        if(expectedSession==null||!expectedSession.equals(snapshot.sessionId)||snapshot.screenGeneration!=expectedGeneration
                ||nowMillis<snapshot.capturedAtMillis||nowMillis-snapshot.capturedAtMillis>2500)
            return status(Status.STALE,pkg,applicationLabel);
        if(snapshot.status==ScreenObservationStatus.PROTECTED_CONTENT)
            return status(Status.SENSITIVE_SCREEN_BLOCKED,pkg,applicationLabel);
        if(pkg==null||pkg.isEmpty()||snapshot.status==ScreenObservationStatus.NO_ACTIVE_WINDOW)
            return status(Status.NO_FOREGROUND_APP,pkg,applicationLabel);
        if(snapshot.status==ScreenObservationStatus.CONTENT_UNAVAILABLE||snapshot.status==ScreenObservationStatus.ACCESS_DENIED
                ||snapshot.status==ScreenObservationStatus.ERROR)
            return status(snapshot.status==ScreenObservationStatus.ACCESS_DENIED?Status.DENIED:snapshot.status==ScreenObservationStatus.ERROR?Status.ERROR:Status.UNAVAILABLE,pkg,applicationLabel);
        if(expectedPackage==null||!expectedPackage.equals(pkg))return status(Status.STALE,pkg,applicationLabel);
        if(pkg.equals(ownPackage)||(excludedPackages!=null&&excludedPackages.contains(pkg)))
            return status(Status.DENIED,pkg,applicationLabel);
        if(snapshot.nodeCount>300||snapshot.maxDepth>30)return status(Status.OVERSIZED,pkg,applicationLabel);
        java.util.ArrayList<ScreenNode> activeNodes=new java.util.ArrayList<>();
        for(ScreenNode node:snapshot.nodes)if(node.windowId==snapshot.activeWindowId)activeNodes.add(node);
        if(activeNodes.isEmpty())return status(Status.UNAVAILABLE,pkg,applicationLabel);
        for(ScreenNode node:activeNodes)if(isSensitive(node))return status(Status.SENSITIVE_SCREEN_BLOCKED,pkg,applicationLabel);

        JSONObject root=new JSONObject();JSONArray nodes=new JSONArray();Set<String> ids=new HashSet<>();
        for(ScreenNode node:activeNodes)ids.add(node.id);
        try {
            root.put("status",Status.OBSERVED.name()).put("package_name",cap(pkg,200));
            if(applicationLabel!=null&&!applicationLabel.isEmpty())root.put("application_label",cap(applicationLabel,200));
            root.put("truncated",snapshot.truncated);
            for(ScreenNode node:activeNodes) {
                if(node.text.length()>300||node.contentDescription.length()>300||node.childIds.size()>50)
                    return status(Status.OVERSIZED,pkg,applicationLabel);
                String text=node.editable?"":redact(node.text);
                String description=node.editable?"":redact(node.contentDescription);
                JSONObject item=new JSONObject().put("id",cap(node.id,100)).put("parent_id",ids.contains(node.parentId)?cap(node.parentId,100):"")
                        .put("class_name",cap(node.className,200)).put("text",text)
                        .put("content_description",description).put("clickable",node.clickable)
                        .put("scrollable",node.scrollable).put("enabled",node.enabled).put("focused",node.focused);
                JSONArray children=new JSONArray();int childLimit=Math.min(50,node.childIds.size());
                for(int i=0;i<childLimit;i++)if(ids.contains(node.childIds.get(i)))children.put(cap(node.childIds.get(i),100));
                item.put("children",children);nodes.put(item);
            }
            root.put("nodes",nodes);
            if(bytes(root)>MAX_SERIALIZED_BYTES)return status(Status.OVERSIZED,pkg,applicationLabel);
            return new ScreenObservation(Status.OBSERVED,pkg,applicationLabel,root,snapshot.sessionId,snapshot.screenGeneration,snapshot.capturedAtMillis);
        } catch(JSONException impossible){return status(Status.SERIALIZATION_ERROR,pkg,applicationLabel);}
    }

    public JSONObject toJson() { try{return new JSONObject(payload.toString());}catch(JSONException impossible){throw new IllegalStateException(impossible);} }
    public int serializedBytes(){return bytes(payload);}

    private static boolean isSensitive(ScreenNode node) {
        String reason=node.redactionReason==null?"":node.redactionReason.toLowerCase(Locale.ROOT);
        if(reason.contains("password")||reason.contains("sensitive field")||reason.contains("one-time")
                ||reason.contains("credential-like")||reason.contains("payment-card"))return true;
        String text=(node.text==null?"":node.text)+" "+(node.contentDescription==null?"":node.contentDescription);
        if(SENSITIVE_LABEL.matcher(text).find()||CARD.matcher(text).find()||TOKEN.matcher(text).find())return true;
        return OTP.matcher(text.trim()).matches();
    }
    private static String redact(String value) { if(value==null||value.isEmpty())return "";return cap(PHONE.matcher(EMAIL.matcher(value).replaceAll("[redacted email]")).replaceAll("[redacted phone]"),300); }
    private static String cap(String value,int max){if(value==null)return "";return value.length()<=max?value:value.substring(0,max);}
    private static int bytes(JSONObject value){return value.toString().getBytes(StandardCharsets.UTF_8).length;}
}
