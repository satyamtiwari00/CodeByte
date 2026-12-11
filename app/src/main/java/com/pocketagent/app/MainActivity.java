package com.pocketagent.app;
import android.app.*;import android.os.*;import android.content.*;import android.view.*;import android.widget.*;import android.webkit.*;import android.security.keystore.*;
import org.json.*;import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import java.nio.file.*;import java.util.*;import javax.crypto.*;import javax.crypto.spec.GCMParameterSpec;import java.security.KeyStore;
public class MainActivity extends Activity {
 LinearLayout root,body; EditText prompt; TextView output, streamPreview; String liveSummary = ""; Button send; File workspace; JSONArray history=new JSONArray(); volatile boolean busy=false; final int PICK=12,EXPORT=13; File exporting;
 int bg, fg, muted, surface, line, accent;
 AstryxTokens palette;
 String appearance = "System";
 String draft = "";
 ChatSessions sessions;
 final Handler draftHandler = new Handler(Looper.getMainLooper());
 final Runnable saveDraftLater = () -> saveDraft();
 String page="Agent",mode="Agent"; LinearLayout quick; ScrollView chatScroll; TextView status; AgentSession activeSession; IntegrationsScreen integrations; ProviderSettings providers; android.app.AlertDialog pendingToolApproval; final int EXPORT_PROJECT=14, IMPORT_EXTENSION=15, ATTACH_CHAT=16;
 String attachedName="", attachedText="", attachedImage="", attachedMime=""; String projectId="default"; File projectRoot; final int MAX_PROJECTS=20; boolean highlighting=false;
 @Override public void onCreate(Bundle state) {
    appearance = getPreferences(0).getString("appearance", "System");
    if (!Arrays.asList("System", "Light", "Dark").contains(appearance)) appearance = "System";
    boolean systemDark = (getResources().getConfiguration().uiMode
            & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    palette = AstryxTokens.resolve(appearance, systemDark);
    setTheme(palette.dark ? R.style.CodeByteDark : R.style.CodeByteLight);
    super.onCreate(state);
    bg = palette.canvas;
    fg = palette.text;
    muted = palette.muted;
    surface = palette.surface;
    line = palette.border;
    accent = palette.accent;
    projectRoot = new File(getFilesDir(), "projects");
    projectRoot.mkdirs();
    projectId = getPreferences(0).getString("project", "default");
    if (!projectId.matches("[A-Za-z0-9_-]{1,40}")) projectId = "default";
    workspace = projectDirectory(projectId);
    workspace.mkdirs();
    loadChats();
    integrations = new IntegrationsScreen(this);
    providers = new ProviderSettings(this);
    if (state != null) {
        mode = state.getString("mode", "Agent");
    }
    if (state != null && state.getBoolean("settings")) settings();
    else home();
 }
 @Override protected void onSaveInstanceState(Bundle state) {
    super.onSaveInstanceState(state);
    state.putString("mode", mode);
    state.putBoolean("settings", page.equals("Settings"));
 }
 void changeAppearance(String value) {
    if (appearance.equals(value) || busy) return;
    if (getPreferences(0).edit().putString("appearance", value).commit()) recreate();
    else toast("Appearance could not be saved");
 }
 int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
 android.graphics.drawable.GradientDrawable shape(int color,int border,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;}
 LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
 LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 @Override protected void onPause() {
     draftHandler.removeCallbacks(saveDraftLater);
     saveDraft();
     super.onPause();
 }
 String historyKey() { return projectId.equals("default") ? "history" : "history_" + projectId; }
 File projectDirectory(String id) { return id.equals("default") ? new File(getFilesDir(), "workspace") : new File(projectRoot, id); }
 android.util.AtomicFile chatFile() {
     return new android.util.AtomicFile(new File(new File(getFilesDir(), "chat-sessions"), projectId + ".json"));
 }
 void loadChats() {
     try {
         android.util.AtomicFile file = chatFile();
         try {
             sessions = ChatSessions.read(new String(file.readFully(), StandardCharsets.UTF_8));
         } catch (FileNotFoundException absent) {
             if (file.getBaseFile().exists()
                     || new File(file.getBaseFile().getPath() + ".bak").exists()) throw absent;
             sessions = ChatSessions.migrate(getPreferences(0).getString(historyKey(), "[]"));
         }
         bindChat();
     } catch (Exception e) {
         sessions = null;
         history = new JSONArray();
         draft = "";
         toast("Chats could not be opened. Saved data was left unchanged.");
     }
 }
 void bindChat() {
     prompt = null;
     history = sessions.active().messages;
     draft = sessions.active().draft;
 }
 void writeChats() throws Exception {
     byte[] bytes = sessions.encode().getBytes(StandardCharsets.UTF_8);
     android.util.AtomicFile file = chatFile();
     FileOutputStream out = file.startWrite();
     try {
         out.write(bytes);
         file.finishWrite(out);
     } catch (Exception e) {
         file.failWrite(out);
         throw e;
     }
     if (!Arrays.equals(bytes, file.readFully())) throw new IOException("Chat write could not be verified");
     if (getPreferences(0).contains(historyKey())) getPreferences(0).edit().remove(historyKey()).apply();
 }
 String composerText() { return prompt == null ? draft : prompt.getText().toString(); }
 boolean saveDraft() {
     if (sessions == null) return true;
     String text = composerText();
     ChatSessions.Chat chat = sessions.active();
     if (text.equals(chat.draft)) return true;
     String before = chat.draft;
     chat.draft = text;
     try {
         writeChats();
         return true;
     } catch (Exception e) {
         chat.draft = before;
         toast("Chat draft could not be saved");
         return false;
     }
 }
 void newChat() { changeChat(() -> sessions.create()); }
 void showSessions() {
     if (busy) { toast("Stop the current request first"); return; }
     if (sessions == null) { toast("Saved chats are unavailable"); return; }
     new SessionPicker(this).show();
 }
 void forkChat(ChatSessions.Chat source) {
     changeChat(() -> sessions.fork(source));
 }
 void forkChatBefore(ChatSessions.Chat source, int messageIndex) {
     changeChat(() -> sessions.forkBefore(source, messageIndex));
 }
 interface ChatChange { void run() throws JSONException; }
 void changeChat(ChatChange change) {
     if (busy) { toast("Stop the current request first"); return; }
     if (sessions == null) { toast("Saved chats are unavailable"); return; }
     String snapshot = null;
     String previous = sessions.active().id;
     String currentDraft = composerText();
     try {
         snapshot = sessions.encode();
         sessions.active().draft = currentDraft;
         change.run();
         writeChats();
     } catch (Exception e) {
         try {
             if (snapshot != null) {
                 sessions = ChatSessions.read(snapshot);
                 bindChat();
                 draft = currentDraft;
             }
         } catch (JSONException ignored) {}
         home();
         toast("Chat change could not be saved");
         return;
     }
     if (!previous.equals(sessions.active().id)) clearChatAttachments();
     bindChat();
     home();
 }
 void clearChatAttachments() {
    integrations.clearAttachment();
    attachedName = attachedText = attachedImage = attachedMime = "";
 }
 void switchProject(String id) {
     if (busy) { toast("Stop the current request first"); return; }
     if (!id.matches("[A-Za-z0-9_-]{1,40}")) { toast("Use 1–40 letters, numbers, underscores or hyphens"); return; }
     File dest = projectDirectory(id);
     File[] projects = projectRoot.listFiles();
     if (!dest.exists() && projects != null && projects.length >= MAX_PROJECTS) { toast("Project limit reached"); return; }
     if (!saveDraft()) return;
     if (!dest.exists() && !dest.mkdirs()) { toast("Unable to create project"); return; }
     clearChatAttachments();
     prompt = null;
     projectId = id;
     workspace = dest;
     getPreferences(0).edit().putString("project", id).apply();
     loadChats();
     home();
 }
 void projects(){if(busy){toast("Stop the current request first");return;}ArrayList<String> ids=new ArrayList<>();ids.add("default");File[] dirs=projectRoot.listFiles();if(dirs!=null)for(File d:dirs)if(d.isDirectory()&&d.getName().matches("[A-Za-z0-9_-]{1,40}"))ids.add(d.getName());Collections.sort(ids);new AlertDialog.Builder(this).setTitle("Switch project").setItems(ids.toArray(new String[0]),(d,w)->switchProject(ids.get(w))).setPositiveButton("New project",(d,w)->{EditText e=field("","Project name");new AlertDialog.Builder(this).setTitle("New local project").setView(e).setPositiveButton("Create",(a,b)->switchProject(e.getText().toString().trim())).setNegativeButton("Cancel",null).show();}).setNegativeButton("Cancel",null).show();}
 void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
 TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextColor(fg);t.setTextSize(size);t.setPadding(dp(2),dp(6),dp(2),dp(6));t.setLineSpacing(dp(3),1f);return t;}
 TextView caption(String s){TextView t=text(s,12);t.setTextColor(muted);return t;}
 TextView title(String s,int size){TextView t=text(s,size);t.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));return t;}
 TextView mono(String s,int size){TextView t=text(s,size);t.setTypeface(android.graphics.Typeface.MONOSPACE);return t;}
 EditText field(String s,String hint){EditText e=new EditText(this);e.setTextColor(fg);e.setHintTextColor(muted);e.setTextSize(15);e.setHint(hint);e.setText(s);e.setBackground(shape(surface,line,AstryxTokens.CONTROL_RADIUS));e.setPadding(dp(14),dp(12),dp(14),dp(12));return e;}
 Button button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(13);b.setTextColor(fg);b.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));b.setMinHeight(dp(AstryxTokens.TOUCH));b.setMinimumHeight(dp(AstryxTokens.TOUCH));b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(12),dp(8),dp(12),dp(8));b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(palette.dark ? 0x20ffffff : 0x18002922),shape(surface,line,AstryxTokens.CONTROL_RADIUS),null));b.setOnClickListener(v->r.run());return b;}
 Button primary(String s,Runnable r){Button b=button(s,r);b.setTextColor(palette.onAccent);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22000000),shape(accent,0,12),null));return b;}
 void addWeighted(LinearLayout l,View v,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginEnd(dp(margin));l.addView(v,p);}
 void shell() {
    if (prompt != null) {
        draft = prompt.getText().toString();
        prompt = null;
    }
    root = vertical();
    root.setBackgroundColor(bg);
    getWindow().setStatusBarColor(bg);
    getWindow().setNavigationBarColor(bg);
    int statusFlags = palette.dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
    getWindow().getDecorView().setSystemUiVisibility(statusFlags);
    root.setPadding(dp(16), dp(8), dp(16), dp(8));
    setContentView(root);
    root.setOnApplyWindowInsetsListener((view, insets) -> {
        view.setPadding(dp(16) + insets.getSystemWindowInsetLeft(), dp(8) + insets.getSystemWindowInsetTop(),
                dp(16) + insets.getSystemWindowInsetRight(), dp(8) + insets.getSystemWindowInsetBottom());
        return insets.consumeSystemWindowInsets();
    });
    root.requestApplyInsets();

    LinearLayout header = horizontal();
    Button menuButton = button("☰", this::showNavigation);
    menuButton.setContentDescription("Open navigation");
    header.addView(menuButton);
    ImageView mark = new ImageView(this);
    mark.setId(R.id.codebyte_header_logo);
    mark.setImageResource(R.drawable.codebyte_mark);
    mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
    mark.setPadding(dp(3), dp(3), dp(3), dp(3));
    mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    mark.setBackground(shape(getColor(R.color.codebyte_icon_background), 0, 12));
    header.addView(mark, new LinearLayout.LayoutParams(dp(40), dp(40)));
    TextView brand = title("CodeByte", 20);
    brand.setContentDescription("CodeByte");
    brand.setPadding(dp(11), 0, 0, 0);
    header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
    Button projects = button("Projects", this::projects);
    projects.setContentDescription("Projects");
    header.addView(projects);
    root.addView(header);
    gap(root, 12);

    body = vertical();
    root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
 }
 void showNavigation() {
    final Dialog drawer = new Dialog(this);
    LinearLayout panel = vertical();
    panel.setPadding(dp(16), dp(24), dp(16), dp(24));
    panel.setBackgroundColor(bg);
    LinearLayout branding = horizontal();
    ImageView mark = new ImageView(this);
    mark.setImageResource(R.drawable.codebyte_mark);
    mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
    mark.setPadding(dp(3), dp(3), dp(3), dp(3));
    mark.setBackground(shape(getColor(R.color.codebyte_icon_background), 0, 12));
    mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    branding.addView(mark, new LinearLayout.LayoutParams(dp(48), dp(48)));
    TextView brand = title("CodeByte", 22);
    brand.setPadding(dp(12), 0, 0, 0);
    branding.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
    Button close = button("×", drawer::dismiss);
    close.setContentDescription("Close navigation");
    branding.addView(close);
    panel.addView(branding);
    gap(panel, 24);
    panel.addView(caption("WORKSPACE"));
    gap(panel, 8);
    String[] destinations = {"Chat", "Files", "Tools", "Settings"};
    for (String destination : destinations) {
        boolean selected = page.equals(destination.equals("Chat") ? "Agent" : destination);
        Button item = button(destination, () -> {
            drawer.dismiss();
            switch (destination) {
                case "Chat": home(); break;
                case "Files": files(); break;
                case "Tools": integrations.show(); break;
                default: settings();
            }
        });
        item.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        item.setSelected(selected);
        item.setTextColor(selected ? accent : fg);
        item.setBackground(shape(selected ? palette.selected : surface, 0, 12));
        panel.addView(item, new LinearLayout.LayoutParams(-1, dp(52)));
        gap(panel, 6);
    }
    drawer.setContentView(panel);
    Window window = drawer.getWindow();
    if (window != null) {
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams params = window.getAttributes();
        params.gravity = Gravity.START | Gravity.TOP;
        params.dimAmount = 0.55f;
        window.setAttributes(params);
    }
    drawer.show();
    if (window != null) window.setLayout(Math.min(dp(300), getResources().getDisplayMetrics().widthPixels - dp(40)), -1);
 }

 void home() {
    page = "Agent";
    shell();
    LinearLayout top = horizontal();
    TextView heading = title(projectId.equals("default") ? "Workspace" : projectId, 22);
    heading.setSingleLine(true);
    heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
    top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
    top.addView(button("Chats", this::showSessions));
    body.addView(top);
    if (sessions != null) body.addView(caption(sessions.active().title));
    ModelGateway.Profile profile = modelProfile();
    String pinned = chatProviderProfileId();
    String activeLabel = providers.profileLabel(pinned);
    status = caption(busy ? "Working…" : profile.model.isEmpty()
            ? (pinned.isEmpty() ? "Choose a model in Settings" : "Saved chat model unavailable")
            : activeLabel + " · " + profile.model + (pinned.isEmpty() ? " (app default)" : ""));
    status.setSingleLine(true);
    status.setEllipsize(android.text.TextUtils.TruncateAt.END);
    body.addView(status);
    Button chooseModel = button("Choose model", providers::chooseSavedProfile);
    chooseModel.setContentDescription("Choose model");
    body.addView(chooseModel);

    chatScroll = new ScrollView(this);
    chatScroll.setFillViewport(true);
    LinearLayout content = vertical();
    quick = vertical();
    gap(quick, 16);
    quick.addView(title("Work on this project", 25));
    gap(quick, 6);
    for (String[] item : new String[][]{
            {"Fix a bug", "Inspect my project and identify a bug."},
            {"Plan a feature", "Help me plan the next feature for this project."},
            {"Review the code", "Review my project and recommend verification steps."}}) {
        Button starter = button(item[0] + "   ›", () -> {
            prompt.setText(item[1]);
            prompt.setSelection(prompt.length());
            prompt.requestFocus();
        });
        starter.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        quick.addView(starter);
        gap(quick, 7);
    }
    content.addView(quick);
    output = text("", 15);
    output.setTextIsSelectable(true);
    content.addView(output);
    streamPreview = text("", 15);
    content.addView(streamPreview);
    renderStreamPreview();
    chatScroll.addView(content);
    body.addView(chatScroll, new LinearLayout.LayoutParams(-1, 0, 1));
    gap(body, 8);

    LinearLayout composer = vertical();
    composer.setBackground(shape(surface, line, AstryxTokens.PANEL_RADIUS));
    composer.setPadding(dp(10), dp(6), dp(10), dp(8));
    ScrollView commandScroll = new ScrollView(this);
    commandScroll.setFillViewport(false);
    commandScroll.setVisibility(View.GONE);
    LinearLayout commandList = vertical();
    commandScroll.addView(commandList);
    composer.addView(commandScroll, new LinearLayout.LayoutParams(-1, dp(190)));
    prompt = field(draft, "Ask anything · type / for commands");
    prompt.setContentDescription("Chat message");
    prompt.setBackgroundColor(android.graphics.Color.TRANSPARENT);
    prompt.setMinLines(2);
    prompt.setMaxLines(5);
    prompt.setGravity(Gravity.TOP);
    composer.addView(prompt);

    LinearLayout actions = horizontal();
    Button modeButton = button(mode + " ▾", () -> new AlertDialog.Builder(this).setTitle("Choose mode")
            .setItems(new String[]{"Agent", "Plan", "Ask"}, (dialog, selected) -> {
                mode = new String[]{"Agent", "Plan", "Ask"}[selected];
                ((Button) actions.getChildAt(0)).setText(mode + " ▾");
            }).show());
    actions.addView(modeButton);
    Runnable updateCommands = () -> {
        String input = prompt.getText().toString().trim();
        if (!input.startsWith("/") || input.contains(" ") || input.contains("\n")) {
            commandScroll.setVisibility(View.GONE);
            return;
        }
        commandList.removeAllViews();
        int matches = 0;
        for (String[] command : SLASH_COMMANDS) {
            if (!command[0].startsWith(input.toLowerCase(Locale.ROOT))) continue;
            matches++;
            Button option = button(command[0] + "  ·  " + command[1], () -> runSlash(command[0], modeButton));
            option.setContentDescription(command[0] + " " + command[1]);
            option.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            commandList.addView(option);
        }
        if (matches == 0) commandList.addView(caption("No matching commands"));
        commandScroll.setVisibility(View.VISIBLE);
    };
    prompt.addTextChangedListener(new android.text.TextWatcher() {
        @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
             updateCommands.run();
             draftHandler.removeCallbacks(saveDraftLater);
             draftHandler.postDelayed(saveDraftLater, 450);
         }
        @Override public void afterTextChanged(android.text.Editable text) {}
    });
    updateCommands.run();
    actions.addView(button("＋", () -> {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.setType("*/*");
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(picker, ATTACH_CHAT);
    }));
    actions.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
    send = primary(busy ? "Stop" : "Send", () -> {
        if (busy) stopSession();
        else {
            String message = prompt.getText().toString().trim();
            boolean command = false;
            for (String[] item : SLASH_COMMANDS) if (item[0].equalsIgnoreCase(message)) {
                runSlash(item[0], modeButton);
                command = true;
                break;
            }
            if (!command && message.startsWith("/") && !message.contains(" ") && !message.contains("\n"))
                toast("Unknown command. Type / to see available commands.");
            else if (!command) runAgent();
        }
    });
    actions.addView(send);
    composer.addView(actions);
    body.addView(composer);
    if (!attachedName.isEmpty()) body.addView(button("Attached · " + attachedName + "  ×", () -> {
        attachedName = ""; attachedText = ""; attachedImage = ""; attachedMime = ""; home();
    }));
    if (!integrations.contextAttachment().isEmpty()) body.addView(caption("Connector result attached"));
    refreshChat();
 }
 static final String[][] SLASH_COMMANDS = {
        {"/models", "Choose a saved model"}, {"/mode", "Choose Agent, Plan or Ask"},
        {"/agent", "Use Agent mode"}, {"/plan", "Use Plan mode"}, {"/ask", "Use Ask mode"},
        {"/files", "Open project files"}, {"/tools", "Open connectors and skills"},
        {"/settings", "Open settings"}, {"/projects", "Switch projects"},
        {"/attach", "Attach a file"}, {"/new", "Start a new chat"},
         {"/sessions", "Open saved chats"}, {"/fork", "Fork this chat"},
         {"/skills", "Open the skills library"}, {"/help", "List chat commands"},
         {"/codebyte", "Draft a local CodeByte improvement"}
 };
 void runSlash(String command, Button modeButton) {
    if (busy) { toast("Stop the running task before using commands"); return; }
    prompt.setText("");
    switch (command) {
        case "/models": providers.chooseSavedProfile(); break;
        case "/mode": modeButton.performClick(); break;
        case "/agent": case "/plan": case "/ask":
            mode = command.equals("/agent") ? "Agent" : command.equals("/plan") ? "Plan" : "Ask";
            modeButton.setText(mode + " ▾");
            toast(mode + " mode selected"); break;
        case "/files": files(); break;
        case "/tools": integrations.show(); break;
        case "/settings": settings(); break;
        case "/projects": projects(); break;
        case "/attach":
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            picker.setType("*/*"); picker.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(picker, ATTACH_CHAT); break;
        case "/new": newChat(); break;
        case "/sessions": showSessions(); break;
        case "/fork":
            if (sessions == null) toast("Saved chats are unavailable");
            else forkChat(sessions.active());
            break;
        case "/skills": integrations.skills(); break;
        case "/help":
            String[] commands = new String[SLASH_COMMANDS.length];
            for (int i = 0; i < commands.length; i++)
                commands[i] = SLASH_COMMANDS[i][0] + "  ·  " + SLASH_COMMANDS[i][1];
            new AlertDialog.Builder(this).setTitle("Chat commands").setItems(commands,
                    (dialog, selected) -> runSlash(SLASH_COMMANDS[selected][0], modeButton))
                    .setNegativeButton("Close", null).show();
            break;
        case "/codebyte":
            if (!projectId.equals(CodeByteRepo.PROJECT)) { integrations.codeByteOnGitHub(); break; }
            mode = "Agent";
            modeButton.setText("Agent ▾");
            prompt.setText("Improve this local CodeByte source snapshot. Inspect the relevant files first. "
                    + "If needed, cross-check the original satyamtiwari00/CodeByte repo with approved read-only tools. "
                    + "Propose a small local change for my review. List tests I should run and say which were not run. "
                    + "Do not push, publish, or modify the installed app. My requirement: ");
            prompt.setSelection(prompt.length());
            break;
    }
 }
 void showStreamPreview(String summary) {
    liveSummary = summary;
    if (!page.equals("Agent") || streamPreview == null || !busy) return;
    boolean atBottom = !chatScroll.canScrollVertically(1);
    renderStreamPreview();
    ScrollView scroller = chatScroll;
    if (atBottom) scroller.post(() -> {
        if (page.equals("Agent") && busy && chatScroll == scroller)
            scroller.scrollTo(0, scroller.getChildAt(0).getHeight());
    });
 }
 void renderStreamPreview() {
    streamPreview.setText(liveSummary.isEmpty() ? "" : "CODEBYTE · Receiving…\n" + liveSummary);
    streamPreview.setVisibility(liveSummary.isEmpty() ? View.GONE : View.VISIBLE);
 }
 void refreshChat(){if(output==null||!page.equals("Agent"))return;android.text.SpannableStringBuilder b=new android.text.SpannableStringBuilder();for(int i=0;i<history.length();i++){JSONObject m=history.optJSONObject(i);if(m==null)continue;boolean user=m.optString("role").equals("user");int start=b.length();b.append(user?"YOU":"CODEBYTE").append("\n");b.setSpan(new android.text.style.ForegroundColorSpan(user?muted:accent),start,b.length(),33);b.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),start,b.length(),33);b.append(m.optString("content")).append("\n\n");}if(busy)b.append("Working…");output.setText(b);output.setVisibility(b.length()==0?View.GONE:View.VISIBLE);quick.setVisibility(b.length()==0?View.VISIBLE:View.GONE);chatScroll.post(()->chatScroll.fullScroll(View.FOCUS_DOWN));}
 String renderHistory(){StringBuilder b=new StringBuilder();for(int i=0;i<history.length();i++){JSONObject m=history.optJSONObject(i);if(m!=null)b.append(m.optString("role").equals("user")?"YOU\n":"AGENT\n").append(m.optString("content")).append("\n\n");}return b.length()==0?"Ask me to inspect or modify your project. Configure an API first.":b.toString();}
 void settings() {
    providers.show();
 }
 @Override public void onBackPressed() {
    if (page.equals("Settings") && providers.back()) return;
    if (!page.equals("Agent")) {
        home();
        return;
    }
    super.onBackPressed();
 }
 String chatProviderProfileId() {
    return sessions == null ? "" : sessions.active().providerProfileId;
 }
 ModelGateway.Profile modelProfile() {
    return providers.forChat(chatProviderProfileId());
 }
 void pickExtension() {
    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
    picker.setType("*/*");
    picker.addCategory(Intent.CATEGORY_OPENABLE);
    startActivityForResult(picker, IMPORT_EXTENSION);
 }
 javax.crypto.SecretKey secret()throws Exception{KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);if(!ks.containsAlias("pocket_key")){KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");g.init(new KeyGenParameterSpec.Builder("pocket_key",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());g.generateKey();}return (javax.crypto.SecretKey)ks.getKey("pocket_key",null);}
 void saveSecret(String namespace, String value) throws Exception {
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE, secret());
    byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
    getPreferences(0).edit()
            .putString("iv" + namespace, android.util.Base64.encodeToString(cipher.getIV(), 2))
            .putString("cipher" + namespace, android.util.Base64.encodeToString(encrypted, 2)).apply();
 }
 String loadSecret(String namespace) throws Exception {
    String encrypted = getPreferences(0).getString("cipher" + namespace, null);
    if (encrypted == null) return "";
    byte[] iv = android.util.Base64.decode(getPreferences(0).getString("iv" + namespace, ""), 2);
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.DECRYPT_MODE, secret(), new GCMParameterSpec(128, iv));
    return new String(cipher.doFinal(android.util.Base64.decode(encrypted, 2)), StandardCharsets.UTF_8);
 }
 File safe(String p)throws Exception{if(p==null||p.trim().isEmpty()||p.startsWith("/")||p.contains("\\"))throw new IOException("Invalid path");File f=new File(workspace,p).getCanonicalFile();if(!f.getPath().startsWith(workspace.getCanonicalPath()+File.separator))throw new IOException("Outside workspace");return f;}
 String read(File f)throws Exception{if(f.length()>250000)throw new IOException("File too large");return new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8);}
 void write(File f,String s)throws Exception{byte[] bytes=s.getBytes(StandardCharsets.UTF_8);if(bytes.length>250000)throw new IOException("File too large");f.getParentFile().mkdirs();File temp=File.createTempFile(".pocket-write-",".tmp",f.getParentFile());try{Files.write(temp.toPath(),bytes);Files.move(temp.toPath(),f.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}finally{temp.delete();}}
 void collect(File dir,ArrayList<File> list){if(Files.isSymbolicLink(dir.toPath()))return;File[] a=dir.listFiles();if(a==null)return;Arrays.sort(a);for(File f:a){if(list.size()>=200)return;if(Files.isSymbolicLink(f.toPath()))continue;if(f.isDirectory())collect(f,list);else list.add(f);}}
 String rel(File f){return workspace.toURI().relativize(f.toURI()).getPath();}
 void files(){page="Files";shell();body.addView(title("Project files",24));body.addView(caption("LOCAL WORKSPACE / "+projectId));gap(body,8);body.addView(button("Search workspace",()->searchWorkspace()));body.addView(button("Editor · "+integrations.editor().name,integrations::chooseEditor));body.addView(button("Project instructions",this::showProjectInstructions));body.addView(button("New file",()->{EditText p=field("","src/index.html");new AlertDialog.Builder(this).setTitle("File path").setView(p).setPositiveButton("Open",(d,w)->{try{edit(safe(p.getText().toString()));}catch(Exception e){toast(e.getMessage());}}).setNegativeButton("Cancel",null).show();}));body.addView(button("Export workspace ZIP",()->{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/zip");i.putExtra(Intent.EXTRA_TITLE,"CodeByte-project.zip");startActivityForResult(i,EXPORT_PROJECT);}));body.addView(button("Import file",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK);}));ScrollView sc=new ScrollView(this);LinearLayout l=vertical();ArrayList<File> list=new ArrayList<>();collect(workspace,list);for(File f:list)l.addView(button(rel(f),()->edit(f)));sc.addView(l);body.addView(sc,new LinearLayout.LayoutParams(-1,0,1));}
 void showProjectInstructions() {
    String[] names = {ProjectGuidance.PRIMARY, ProjectGuidance.LEGACY};
    new AlertDialog.Builder(this).setTitle("Project instructions")
            .setMessage("Root guidance is sent to your selected model when you chat in this project. Keep keys and private data out. Guidance cannot grant tool permissions.")
            .setPositiveButton("Edit AGENTS.md", (dialog, which) -> editProjectInstructions(names[0]))
            .setNeutralButton("Edit SKILL.md", (dialog, which) -> editProjectInstructions(names[1]))
            .setNegativeButton("Cancel", null).show();
 }
 void editProjectInstructions(String name) {
    try {
        edit(ProjectGuidance.pathFor(workspace, name).toFile());
    } catch (Exception error) {
        toast(error.getMessage());
    }
 }
 void addSyntax(EditText e){final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());final Runnable paint=()->{android.text.Editable v=e.getText();for(CodeSpan span:v.getSpans(0,v.length(),CodeSpan.class))v.removeSpan(span);if(v.length()>30000)return;String source=v.toString();java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?m)//[^\\n]*|#[^\\n]*|\\b(?:class|public|private|static|void|def|import|from|return|if|else|for|while|const|let|var|function|async|await|new|true|false|null|None)\\b|\\b[0-9]+(?:\\.[0-9]+)?\\b").matcher(source);int count=0;while(m.find()&&count++<1600){String word=m.group();int color=word.startsWith("//")||word.startsWith("#")?palette.comment:Character.isDigit(word.charAt(0))?palette.number:palette.keyword;v.setSpan(new CodeSpan(color),m.start(),m.end(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}};e.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int before,int count){handler.removeCallbacks(paint);handler.postDelayed(paint,250);}public void afterTextChanged(android.text.Editable x){}});handler.post(paint);}
 static class CodeSpan extends android.text.style.ForegroundColorSpan{CodeSpan(int color){super(color);}}
 void searchWorkspace(){page="Files";shell();body.addView(title("Search workspace",24));EditText q=field("","Filename or code text");body.addView(q);gap(body,8);LinearLayout results=vertical();ScrollView scroll=new ScrollView(this);scroll.addView(results);Button go=primary("Search",()->{String term=q.getText().toString().trim().toLowerCase(Locale.ROOT);results.removeAllViews();if(term.isEmpty())return;ArrayList<File> list=new ArrayList<>();collect(workspace,list);int count=0;for(File f:list){if(count>=40)break;try{String path=rel(f);String content=read(f);if(path.toLowerCase(Locale.ROOT).contains(term)||content.toLowerCase(Locale.ROOT).contains(term)){results.addView(button(path,()->edit(f)));gap(results,5);count++;}}catch(Exception ignored){}}if(count==0)results.addView(caption("No matching files"));});body.addView(go);gap(body,8);body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));}
 void edit(File f){page="Files";shell();body.addView(button("‹  Back to files",()->files()));body.addView(mono(rel(f),16));EditorProfile editor=integrations.editor();EditText e=field("","Code");e.setTypeface(android.graphics.Typeface.MONOSPACE);e.setTextSize(editor.fontSize);e.setBackground(shape(palette.code,line,8));e.setGravity(Gravity.TOP);e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);e.setHorizontallyScrolling(!editor.wrap);e.setTypeface(android.graphics.Typeface.MONOSPACE);try{if(f.exists())e.setText(read(f));}catch(Exception x){toast(x.getMessage());}if(editor.syntax)addSyntax(e);body.addView(e,new LinearLayout.LayoutParams(-1,0,1));body.addView(primary("Save file",()->{try{write(f,e.getText().toString());toast("Saved");}catch(Exception x){toast(x.getMessage());}}));body.addView(button("Export file",()->{if(!f.exists()){toast("Save first");return;}exporting=f;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/octet-stream");i.putExtra(Intent.EXTRA_TITLE,f.getName());startActivityForResult(i,EXPORT);}));if(f.getName().endsWith(".html"))body.addView(button("Preview HTML (scripts off)",()->{shell();WebView web=new WebView(this);web.getSettings().setJavaScriptEnabled(false);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.getSettings().setBlockNetworkLoads(true);body.addView(web,new LinearLayout.LayoutParams(-1,0,1));web.loadDataWithBaseURL(null,e.getText().toString(),"text/html","UTF-8",null);}));}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(result!=RESULT_OK||data==null)return;try{if(req==ATTACH_CHAT){
        android.net.Uri uri=data.getData();
        String name="attachment";
        try(android.database.Cursor cursor=getContentResolver().query(uri,null,null,null,null)){
            if(cursor!=null&&cursor.moveToFirst()){
                int column=cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if(column>=0)name=cursor.getString(column);
            }
        }
        String type=getContentResolver().getType(uri);
        if(type==null)type="application/octet-stream";
        byte[] bytes;
        try(InputStream input=getContentResolver().openInputStream(uri)){
            if(input==null)throw new IOException("Cannot open file");
            bytes=limited(input, type.startsWith("image/")?2000000:120000);
        }
        String image="", text="";
        if(type.equals("image/jpeg")||type.equals("image/png")||type.equals("image/webp")){
            image=android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP);
        } else if(type.startsWith("text/")||name.matches("(?i).*\\.(json|js|ts|tsx|jsx|py|html|css|md|csv|xml|yaml|yml|java|txt)$")){
            java.nio.charset.CharsetDecoder decoder=StandardCharsets.UTF_8.newDecoder();
            decoder.onMalformedInput(java.nio.charset.CodingErrorAction.REPORT);
            text=decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } else throw new IOException("Choose a text file or JPEG, PNG or WebP image");
        attachedName=name;attachedText=text;attachedImage=image;attachedMime=type;home();return;
    }if(req==IMPORT_EXTENSION){try(InputStream input=getContentResolver().openInputStream(data.getData())){if(input==null)throw new IOException("Unable to open this file");integrations.importText(ApiTransport.utf8(input,48000));}return;}if(req==EXPORT_PROJECT){ArrayList<File> list=new ArrayList<>();collect(workspace,list);try(java.util.zip.ZipOutputStream zip=new java.util.zip.ZipOutputStream(getContentResolver().openOutputStream(data.getData()))){for(File f:list){zip.putNextEntry(new java.util.zip.ZipEntry(rel(f)));Files.copy(f.toPath(),zip);zip.closeEntry();}}toast("Workspace exported");}else if(req==PICK){String name="imported.txt";try(android.database.Cursor c=getContentResolver().query(data.getData(),null,null,null,null)){if(c!=null&&c.moveToFirst()){int idx=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);if(idx>=0)name=c.getString(idx);}}File f=safe(name);if(f.exists())throw new IOException("File already exists");try(InputStream in=getContentResolver().openInputStream(data.getData())){byte[] bytes=limited(in,250000);write(f,new String(bytes,StandardCharsets.UTF_8));}files();}else if(req==EXPORT&&exporting!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){Files.copy(exporting.toPath(),out);}toast("Exported");}}catch(Exception e){toast(e.getMessage());}}
 byte[] limited(InputStream in,int limit)throws Exception{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new IOException("Size limit exceeded");out.write(b,0,n);}return out.toByteArray();}
 void runAgent() {
    if (busy) return;
    String question = prompt.getText().toString().trim();
    if (question.isEmpty()) return;
    ModelGateway.Profile profile = modelProfile();
    if (profile.base.isEmpty() || profile.model.isEmpty()) {
        toast(chatProviderProfileId().isEmpty() ? "Configure an API endpoint and model in Settings"
                : "That chat model is unavailable. Choose a model for this chat.");
        return;
    }
    String message = "Send your prompt, recent history and up to 40,000 characters of project context "
            + "to " + profile.base + "? Tool rounds allowed by this workflow: " + integrations.workflow().toolRounds + ".";
    if (!attachedName.isEmpty()) message += "\n\nAttached file will be sent: " + attachedName;
    if (!attachedImage.isEmpty() && profile.format == 3) {
        toast("Images require an OpenAI-compatible, Anthropic, Gemini or Responses provider");
        return;
    }
    int workers = integrations.workerCount();
    if (workers > 0) message += "\n\n" + workers
            + " specialists each make a model call before the coordinator. Provider limits and charges may apply.";
    if (!integrations.activeMcp().isEmpty()) message += "\n\nThe model will see the enabled MCP tool catalogs. "
            + "Every proposed MCP call requires approval before its arguments leave the app.";
    if (!integrations.activeGuidance().isEmpty()) message += "\n\nEnabled plugin guidance and skills are included.";
    if (!integrations.contextAttachment().isEmpty()) message += "\n\nYour attached connector response is included.";
    if (getPreferences(0).getBoolean("confirmModelSend", false)) {
        new AlertDialog.Builder(this).setTitle("Start coding session").setMessage(message)
                .setPositiveButton("Send", (dialog, which) -> startSession(question))
                .setNegativeButton("Cancel", null).show();
    } else {
        startSession(question);
    }
 }
 void startSession(String question) {
    if (sessions == null) { toast("Saved chats are unavailable"); return; }
    ChatSessions.Chat chat = sessions.active();
    int oldLength = history.length();
    String oldDraft = chat.draft;
    try {
        activeSession = new AgentSession(this, question);
        history.put(msg("user", question + (attachedName.isEmpty() ? "" : "\n[Attached: " + attachedName + "]")));
        chat.draft = "";
        writeChats();
    } catch (Exception error) {
        if (history.length() > oldLength) history.remove(oldLength);
        chat.draft = oldDraft;
        activeSession = null;
        toast("Could not start: " + error.getMessage());
        return;
    }
    integrations.clearAttachment();
    liveSummary = "";
    busy = true;
    send.setText("Stop");
    send.setEnabled(true);
    prompt.setText("");
    refreshChat();
    status.setText("● Working");
    activeSession.launch();
 }
 void stopSession() {
    if (activeSession == null) return;
    activeSession.cancel();
    showStreamPreview("");
    if (pendingToolApproval != null) pendingToolApproval.dismiss();
    if (send != null) send.setEnabled(false);
 }
 void endSession(AgentSession session, String message) {
    if (isDestroyed() || activeSession != session) return;
    activeSession = null;
    liveSummary = "";
    busy = false;
    home();
    toast(message);
 }
 boolean approveMcp(AgentSession session, Extensions.Connection connection, String name, JSONObject arguments)
        throws Exception {
    java.util.concurrent.CompletableFuture<Boolean> decision = new java.util.concurrent.CompletableFuture<>();
    runOnUiThread(() -> {
        if (isDestroyed() || isFinishing() || activeSession != session) {
            decision.complete(false);
            return;
        }
        ScrollView scroll = new ScrollView(this);
        TextView details = mono(connection.url.toString() + "\n\n" + arguments, 13);
        details.setTextIsSelectable(true);
        scroll.addView(details);
        pendingToolApproval = new AlertDialog.Builder(this).setTitle("Allow MCP tool: " + name)
                .setMessage("The shown arguments go to this server. The result returns to your model.")
                .setView(scroll).setPositiveButton("Allow once", (dialog, which) -> decision.complete(true))
                .setNegativeButton("Deny", (dialog, which) -> decision.complete(false)).create();
        pendingToolApproval.setOnDismissListener(dialog -> {
            pendingToolApproval = null;
            decision.complete(false);
        });
        pendingToolApproval.show();
    });
    while (true) {
        session.group.check();
        try {
            return decision.get(250, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException ignored) {}
    }
 }
 @Override protected void onDestroy() {
    stopSession();
    super.onDestroy();
 }
 JSONObject msg(String role,String content)throws Exception{return new JSONObject().put("role",role).put("content",content);}
 boolean shareable(String path){String p=path.toLowerCase(Locale.ROOT);for(String part:p.split("/")){if(part.startsWith(".")||part.contains("secret")||part.contains("credential")||part.contains("password")||part.contains("token")||part.equals("node_modules")||part.equals("build")||part.equals("dist"))return false;}return !(p.endsWith(".pem")||p.endsWith(".key")||p.endsWith(".jks")||p.endsWith(".keystore")||p.endsWith(".p12")||p.endsWith(".pfx"));}
 String toolResult(JSONObject tool)throws Exception{String name=tool.optString("name"),arg=tool.optString("argument","");if(arg.length()>300)throw new IOException("Invalid argument");if(!Arrays.asList("read_file","list_files","search_files").contains(name))throw new IOException("Unknown tool");if(name.equals("read_file")){File f=safe(arg);if(!shareable(rel(f)))throw new IOException("Restricted path");if(!f.isFile())throw new IOException("File does not exist");String t=read(f);return t.substring(0,Math.min(t.length(),12000));}ArrayList<File> list=new ArrayList<>();collect(workspace,list);StringBuilder out=new StringBuilder();for(File f:list){String path=rel(f);if(!shareable(path))continue;if(name.equals("list_files")){out.append(path).append('\n');}else if(name.equals("search_files")){if(arg.isEmpty())throw new IOException("Empty search");String query=arg.toLowerCase(Locale.ROOT);try{String t=read(f);int i=t.toLowerCase(Locale.ROOT).indexOf(query);if(i>=0){out.append(path).append(": ").append(t.substring(Math.max(0,i-80),Math.min(t.length(),i+240))).append('\n');}else if(path.toLowerCase(Locale.ROOT).contains(query))out.append(path).append('\n');}catch(Exception ignored){}}else throw new IOException("Unknown tool");if(out.length()>=12000)break;}return out.substring(0,Math.min(12000,out.length()));}
 JSONObject decodeReply(String raw)throws Exception{String r=raw.trim();if(r.startsWith("```")&&r.lastIndexOf("```")>2)r=r.substring(r.indexOf('\n')+1,r.lastIndexOf("```"));return new JSONObject(r);}
 void finishReply(String reply, boolean requestAllowsEdits) {
    liveSummary = "";
    busy = false;
    String content = reply;
    JSONArray edits = null;
    try {
        JSONObject obj = decodeReply(reply);
        content = obj.optString("summary", reply);
        edits = obj.optJSONArray("edits");
    } catch (Exception ignored) {}
    try {
        history.put(msg("assistant", content));
        sessions.active().draft = composerText();
        writeChats();
    } catch (Exception e) {
        home();
        toast("Reply is visible but could not be saved");
        return;
    }
    home();
    if (requestAllowsEdits && edits != null && edits.length() > 0) review(edits, 0);
 }
 AlertDialog review(JSONArray edits, int index) {
    if (index >= edits.length() || index >= 20) return null;
    try {
        JSONObject item = edits.getJSONObject(index);
        String requestedPath = item.getString("path");
        File file = safe(requestedPath);
        // Android may expose the app directory through more than one path alias.
        String path = workspace.getCanonicalFile().toPath().relativize(file.toPath()).toString();
        String proposed = item.getString("content");
        if (proposed.getBytes(StandardCharsets.UTF_8).length > 250_000)
            throw new IOException("Edit exceeds size limit");
        boolean existed = file.exists();
        String before = existed ? read(file) : "";
        String difference = EditDiff.preview(before, proposed);

        LinearLayout panel = vertical();
        ScrollView scroll = new ScrollView(this);
        TextView preview = mono("", 13);
        preview.setTextIsSelectable(true);
        scroll.addView(preview);
        Button toggle = button("Show full contents", () -> {});
        if (difference != null) panel.addView(toggle);
        int available = getResources().getDisplayMetrics().heightPixels;
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, Math.min(dp(390), available / 2)));
        String full = (difference == null ? "Diff preview unavailable for a large change. Showing full contents.\n\n" : "")
                + (existed ? "CURRENT FILE" : "NEW FILE") + "\n" + before
                + "\n\nPROPOSED FULL CONTENT\n" + proposed;
        preview.setText(difference == null ? full : difference);
        toggle.setOnClickListener(v -> {
            boolean showFull = preview.getText().toString().equals(difference);
            preview.setText(showFull ? full : difference);
            toggle.setText(showFull ? "Show diff" : "Show full contents");
            scroll.scrollTo(0, 0);
        });

        return new AlertDialog.Builder(this).setTitle("Approve edit: " + path).setView(panel)
                .setPositiveButton("Apply", (dialog, which) -> {
                    try {
                        if (!safe(requestedPath).equals(file) || file.exists() != existed
                                || (existed && !read(file).equals(before))) {
                            throw new IOException("File changed after review. Ask for a fresh edit.");
                        }
                        if (existed) {
                            File backup = new File(getFilesDir(), "edit-backups/" + projectId + "/" + path);
                            backup.getParentFile().mkdirs();
                            Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        }
                        write(file, proposed);
                        toast("Saved " + path);
                    } catch (Exception error) {
                        toast(error.getMessage());
                    }
                    review(edits, index + 1);
                })
                .setNegativeButton("Skip", (dialog, which) -> review(edits, index + 1))
                .setNeutralButton("Stop", null).show();
    } catch (Exception error) {
        toast("Edit skipped: " + error.getMessage());
        return review(edits, index + 1);
    }
 }
 void toast(String s){Toast.makeText(this,s==null?"Error":s,Toast.LENGTH_LONG).show();}
}