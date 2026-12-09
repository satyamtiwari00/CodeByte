package com.pocketagent.app;
import android.app.*;import android.os.*;import android.content.*;import android.view.*;import android.widget.*;import android.webkit.*;import android.security.keystore.*;
import org.json.*;import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import java.nio.file.*;import java.util.*;import javax.crypto.*;import javax.crypto.spec.GCMParameterSpec;import java.security.KeyStore;
public class MainActivity extends Activity {
 LinearLayout root,body; EditText prompt; TextView output; Button send; File workspace; String base,model,key=""; JSONArray history=new JSONArray(); volatile boolean busy=false; final int PICK=12,EXPORT=13; File exporting;
 int bg=AstryxTokens.BODY,fg=AstryxTokens.TEXT,muted=AstryxTokens.SECONDARY,surface=AstryxTokens.SURFACE,line=AstryxTokens.BORDER,accent=AstryxTokens.ACCENT; String page="Agent",mode="Agent"; LinearLayout quick; ScrollView chatScroll; TextView status; AgentSession activeSession; IntegrationsScreen integrations; android.app.AlertDialog pendingToolApproval; int modelFormat; final int EXPORT_PROJECT=14; String projectId="default"; boolean streamResponses=true; File projectRoot; final int MAX_PROJECTS=20; boolean highlighting=false;
 @Override public void onCreate(Bundle b){super.onCreate(b);projectRoot=new File(getFilesDir(),"projects");projectRoot.mkdirs();projectId=getPreferences(0).getString("project","default");if(!projectId.matches("[A-Za-z0-9_-]{1,40}"))projectId="default";workspace=projectDirectory(projectId);workspace.mkdirs();base=getPreferences(0).getString("base","");try{history=new JSONArray(getPreferences(0).getString(historyKey(),"[]"));}catch(Exception ignored){}model=getPreferences(0).getString("model","");streamResponses=getPreferences(0).getBoolean("stream",true);modelFormat=getPreferences(0).getInt("modelFormat",0);try{key=loadSecret("");}catch(Exception ignored){} integrations=new IntegrationsScreen(this);home();}
 int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
 android.graphics.drawable.GradientDrawable shape(int color,int border,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;}
 LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
 LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 void persistHistory(){while(history.length()>60)history.remove(0);getPreferences(0).edit().putString(historyKey(),history.toString()).apply();}
 File projectDirectory(String id){return id.equals("default")?new File(getFilesDir(),"workspace"):new File(projectRoot,id);}
 String historyKey(){return projectId.equals("default")?"history":"history_"+projectId;}
 void switchProject(String id){if(busy){toast("Stop the current request first");return;}if(!id.matches("[A-Za-z0-9_-]{1,40}")){toast("Use 1–40 letters, numbers, underscores or hyphens");return;}File dest=projectDirectory(id);File[] projects=projectRoot.listFiles();if(!dest.exists()&&projects!=null&&projects.length>=MAX_PROJECTS){toast("Project limit reached");return;}if(!dest.exists()&&!dest.mkdirs()){toast("Unable to create project");return;}persistHistory();integrations.clearAttachment();projectId=id;workspace=dest;getPreferences(0).edit().putString("project",id).apply();try{history=new JSONArray(getPreferences(0).getString(historyKey(),"[]"));}catch(Exception e){history=new JSONArray();}home();}
 void projects(){if(busy){toast("Stop the current request first");return;}ArrayList<String> ids=new ArrayList<>();ids.add("default");File[] dirs=projectRoot.listFiles();if(dirs!=null)for(File d:dirs)if(d.isDirectory()&&d.getName().matches("[A-Za-z0-9_-]{1,40}"))ids.add(d.getName());Collections.sort(ids);new AlertDialog.Builder(this).setTitle("Switch project").setItems(ids.toArray(new String[0]),(d,w)->switchProject(ids.get(w))).setPositiveButton("New project",(d,w)->{EditText e=field("","Project name");new AlertDialog.Builder(this).setTitle("New local project").setView(e).setPositiveButton("Create",(a,b)->switchProject(e.getText().toString().trim())).setNegativeButton("Cancel",null).show();}).setNegativeButton("Cancel",null).show();}
 void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
 TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextColor(fg);t.setTextSize(size);t.setPadding(dp(2),dp(6),dp(2),dp(6));t.setLineSpacing(dp(3),1f);return t;}
 TextView caption(String s){TextView t=text(s,12);t.setTextColor(muted);return t;}
 TextView title(String s,int size){TextView t=text(s,size);t.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));return t;}
 TextView mono(String s,int size){TextView t=text(s,size);t.setTypeface(android.graphics.Typeface.MONOSPACE);return t;}
 EditText field(String s,String hint){EditText e=new EditText(this);e.setTextColor(fg);e.setHintTextColor(muted);e.setTextSize(15);e.setHint(hint);e.setText(s);e.setBackground(shape(surface,line,AstryxTokens.CONTROL_RADIUS));e.setPadding(dp(14),dp(12),dp(14),dp(12));return e;}
 Button button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(13);b.setTextColor(fg);b.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));b.setMinHeight(dp(AstryxTokens.TOUCH));b.setMinimumHeight(dp(AstryxTokens.TOUCH));b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(12),dp(8),dp(12),dp(8));b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x20ffffff),shape(surface,line,AstryxTokens.CONTROL_RADIUS),null));b.setOnClickListener(v->r.run());return b;}
 Button primary(String s,Runnable r){Button b=button(s,r);b.setTextColor(bg);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22000000),shape(accent,0,12),null));return b;}
 void addWeighted(LinearLayout l,View v,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginEnd(dp(margin));l.addView(v,p);}
 void shell(){root=vertical();root.setBackgroundColor(bg);getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);getWindow().getDecorView().setSystemUiVisibility(0);root.setPadding(dp(18),dp(12),dp(18),dp(12));setContentView(root);root.setOnApplyWindowInsetsListener((v,in)->{int l=in.getSystemWindowInsetLeft(),t=in.getSystemWindowInsetTop(),r=in.getSystemWindowInsetRight(),b=in.getSystemWindowInsetBottom();v.setPadding(dp(18)+l,dp(10)+t,dp(18)+r,dp(10)+b);return in.consumeSystemWindowInsets();});root.requestApplyInsets();
 LinearLayout head=horizontal();TextView mark=mono(">_",18);mark.setTextColor(accent);mark.setGravity(Gravity.CENTER);mark.setBackground(shape(surface,line,AstryxTokens.CONTROL_RADIUS));head.addView(mark,new LinearLayout.LayoutParams(dp(42),dp(42)));LinearLayout brand=vertical();brand.setPadding(dp(11),0,0,0);TextView brandTitle=title("CodeByte",20);brandTitle.setContentDescription("CodeByte");brandTitle.setSingleLine(true);brand.addView(brandTitle);TextView subtitle=caption("CODING WORKSPACE");subtitle.setSingleLine(true);subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);brand.addView(subtitle);head.addView(brand,new LinearLayout.LayoutParams(0,-2,1));Button projectButton=button("Projects",()->projects());projectButton.setContentDescription("Projects");head.addView(projectButton);root.addView(head);gap(root,12);
 body=vertical();root.addView(body,new LinearLayout.LayoutParams(-1,0,1));gap(root,8);
 LinearLayout bar=horizontal();bar.setBackground(shape(surface,line,16));bar.setPadding(dp(5),dp(5),dp(5),dp(5));for(String s:new String[]{"Agent","Files","Tools","Settings"}){Button b=button(s,()->{if(s.equals("Agent"))home();else if(s.equals("Files"))files();else if(s.equals("Tools"))integrations.show();else settings();});boolean active=page.equals(s);b.setBackground(shape(active?AstryxTokens.SELECTED:surface,0,11));b.setTextColor(active?accent:muted);addWeighted(bar,b,s.equals("Settings")?0:4);}root.addView(bar);}
 void home(){page="Agent";shell();LinearLayout top=horizontal();TextView heading=title(projectId.equals("default")?"Session":projectId,18);top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));top.addView(button("+ New chat",()->{if(!busy){history=new JSONArray();persistHistory();home();}}));body.addView(top);status=caption(busy?"● Working · waiting for model":model.isEmpty()?"○ No model connected":"● "+model);status.setTextColor(busy?accent:muted);status.setSingleLine(true);status.setEllipsize(android.text.TextUtils.TruncateAt.END);body.addView(status);gap(body,8);
 chatScroll=new ScrollView(this);chatScroll.setFillViewport(true);LinearLayout content=vertical();content.setPadding(0,dp(4),0,dp(12));quick=vertical();if(history.length()==0&&!busy){gap(quick,18);TextView emblem=mono("WORKSPACE / READY",12);emblem.setTextColor(muted);quick.addView(emblem);quick.addView(title("Start a coding session",24));quick.addView(text("Work with your project files, plan changes, or investigate a problem.",16));gap(quick,12);for(String[] item:new String[][]{{"Build a website","Create a responsive website for my project."},{"Find and fix a bug","Inspect my project and identify a bug."},{"Understand my code","Explain the structure of my current project."}}){Button b=button(item[0]+"   ›",()->{prompt.setText(item[1]);prompt.setSelection(prompt.length());prompt.requestFocus();});b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);quick.addView(b);gap(quick,7);}}content.addView(quick);
 output=text("",15);output.setTextIsSelectable(true);output.setVisibility(history.length()==0&&!busy?View.GONE:View.VISIBLE);content.addView(output);chatScroll.addView(content);body.addView(chatScroll,new LinearLayout.LayoutParams(-1,0,1));gap(body,8);
 LinearLayout composer=vertical();composer.setBackground(shape(surface,line,AstryxTokens.PANEL_RADIUS));composer.setPadding(dp(10),dp(10),dp(10),dp(10));prompt=field("","Ask, plan, or build…");prompt.setBackgroundColor(android.graphics.Color.TRANSPARENT);prompt.setMinLines(2);prompt.setMaxLines(5);prompt.setGravity(Gravity.TOP);composer.addView(prompt);
 LinearLayout actions=horizontal();Button modeButton=button(mode+" ▾",()->new AlertDialog.Builder(this).setTitle("Choose mode").setItems(new String[]{"Agent","Plan","Ask"},(d,w)->{mode=new String[]{"Agent","Plan","Ask"}[w];((Button)actions.getChildAt(0)).setText(mode+" ▾");}).show());actions.addView(modeButton);View space=new View(this);actions.addView(space,new LinearLayout.LayoutParams(0,1,1));send=primary(busy?"Stop":"Send ↑",()->{if(busy){stopSession();}else runAgent();});actions.addView(send);composer.addView(actions);body.addView(composer);String attachment=integrations.contextAttachment().isEmpty()?"":" · Connector result attached";body.addView(caption("File changes require your approval."+attachment));refreshChat();}
 void refreshChat(){if(output==null||!page.equals("Agent"))return;android.text.SpannableStringBuilder b=new android.text.SpannableStringBuilder();for(int i=0;i<history.length();i++){JSONObject m=history.optJSONObject(i);if(m==null)continue;boolean user=m.optString("role").equals("user");int start=b.length();b.append(user?"YOU":"CODEBYTE").append("\n");b.setSpan(new android.text.style.ForegroundColorSpan(user?muted:accent),start,b.length(),33);b.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),start,b.length(),33);b.append(m.optString("content")).append("\n\n");}if(busy)b.append("Working…");output.setText(b);output.setVisibility(b.length()==0?View.GONE:View.VISIBLE);quick.setVisibility(b.length()==0?View.VISIBLE:View.GONE);chatScroll.post(()->chatScroll.fullScroll(View.FOCUS_DOWN));}
 String renderHistory(){StringBuilder b=new StringBuilder();for(int i=0;i<history.length();i++){JSONObject m=history.optJSONObject(i);if(m!=null)b.append(m.optString("role").equals("user")?"YOU\n":"AGENT\n").append(m.optString("content")).append("\n\n");}return b.length()==0?"Ask me to inspect or modify your project. Configure an API first.":b.toString();}
 void settings() {
    page = "Settings";
    shell();
    ScrollView scroll = new ScrollView(this);
    LinearLayout form = vertical();
    scroll.addView(form);
    body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    form.addView(title("Model settings", 24));

    Spinner format = new Spinner(this);
    ArrayAdapter<String> formats = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, ModelGateway.FORMATS);
    formats.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    format.setAdapter(formats);
    format.setSelection(modelProfile().format);
    form.addView(caption("API FORMAT"));
    form.addView(format);

    EditText url = field(base, "HTTPS API base URL");
    EditText modelId = field(model, "Model ID");
    EditText token = field(key, "API key, if required");
    token.setInputType(129);
    form.addView(caption("API BASE URL"));
    form.addView(url);
    form.addView(caption("MODEL ID"));
    form.addView(modelId);
    form.addView(caption("API KEY"));
    form.addView(token);
    Switch streamSwitch = new Switch(this);
    streamSwitch.setText("Stream model responses");
    streamSwitch.setTextColor(fg);
    streamSwitch.setChecked(streamResponses);
    TextView hint = caption("");
    form.addView(hint);
    form.addView(streamSwitch);
    format.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
            String[] examples = {"OpenAI-compatible base usually ends in /v1.",
                    "Anthropic example: https://api.anthropic.com/v1",
                    "Gemini example: https://generativelanguage.googleapis.com/v1beta"};
            hint.setText(examples[index]);
            streamSwitch.setEnabled(index != 2);
        }
        @Override public void onNothingSelected(AdapterView<?> parent) {}
    });
    gap(form, 12);
    form.addView(primary("Save configuration", () -> {
        if (busy) {
            toast("Stop the current request before changing providers");
            return;
        }
        try {
            String selectedBase = ApiTransport.https(url.getText().toString()).toString().replaceAll("/+$", "");
            String selectedModel = modelId.getText().toString().trim();
            if (selectedModel.isEmpty() || selectedModel.length() > 200) throw new IOException("Enter a model ID");
            String selectedKey = token.getText().toString().trim();
            if (selectedKey.length() > 4096 || selectedKey.contains("\n") || selectedKey.contains("\r")) {
                throw new IOException("Invalid API key");
            }
            saveSecret("", selectedKey);
            base = selectedBase;
            model = selectedModel;
            key = selectedKey;
            modelFormat = format.getSelectedItemPosition();
            streamResponses = streamSwitch.isChecked();
            getPreferences(0).edit().putString("base", base).putString("model", model)
                    .putInt("modelFormat", modelFormat).putBoolean("stream", streamResponses).apply();
            home();
        } catch (Exception error) {
            toast(error.getMessage());
        }
    }));
    form.addView(caption("Keys are encrypted with Android Keystore. Your model provider receives the session data you approve."));
 }
 ModelGateway.Profile modelProfile() {
    return new ModelGateway.Profile(modelFormat, base, model, key, streamResponses && modelFormat != 2);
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
 void collect(File dir,ArrayList<File> list){File[] a=dir.listFiles();if(a==null)return;Arrays.sort(a);for(File f:a){if(list.size()>=200)return;if(f.isDirectory())collect(f,list);else list.add(f);}}
 String rel(File f){return workspace.toURI().relativize(f.toURI()).getPath();}
 void files(){page="Files";shell();body.addView(title("Project files",24));body.addView(caption("LOCAL WORKSPACE / "+projectId));gap(body,8);body.addView(button("Search workspace",()->searchWorkspace()));body.addView(button("Project instructions",()->{try{edit(safe("SKILL.md"));}catch(Exception e){toast(e.getMessage());}}));body.addView(button("New file",()->{EditText p=field("","src/index.html");new AlertDialog.Builder(this).setTitle("File path").setView(p).setPositiveButton("Open",(d,w)->{try{edit(safe(p.getText().toString()));}catch(Exception e){toast(e.getMessage());}}).setNegativeButton("Cancel",null).show();}));body.addView(button("Export workspace ZIP",()->{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/zip");i.putExtra(Intent.EXTRA_TITLE,"CodeByte-project.zip");startActivityForResult(i,EXPORT_PROJECT);}));body.addView(button("Import file",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK);}));ScrollView sc=new ScrollView(this);LinearLayout l=vertical();ArrayList<File> list=new ArrayList<>();collect(workspace,list);for(File f:list)l.addView(button(rel(f),()->edit(f)));sc.addView(l);body.addView(sc,new LinearLayout.LayoutParams(-1,0,1));}
 void addSyntax(EditText e){final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());final Runnable paint=()->{android.text.Editable v=e.getText();for(CodeSpan span:v.getSpans(0,v.length(),CodeSpan.class))v.removeSpan(span);if(v.length()>30000)return;String source=v.toString();java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?m)//[^\\n]*|#[^\\n]*|\\b(?:class|public|private|static|void|def|import|from|return|if|else|for|while|const|let|var|function|async|await|new|true|false|null|None)\\b|\\b[0-9]+(?:\\.[0-9]+)?\\b").matcher(source);int count=0;while(m.find()&&count++<1600){String word=m.group();int color=word.startsWith("//")||word.startsWith("#")?0xff9e9e9e:Character.isDigit(word.charAt(0))?0xffffb37e:0xffefa8ff;v.setSpan(new CodeSpan(color),m.start(),m.end(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}};e.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int before,int count){handler.removeCallbacks(paint);handler.postDelayed(paint,250);}public void afterTextChanged(android.text.Editable x){}});handler.post(paint);}
 static class CodeSpan extends android.text.style.ForegroundColorSpan{CodeSpan(int color){super(color);}}
 void searchWorkspace(){page="Files";shell();body.addView(title("Search workspace",24));EditText q=field("","Filename or code text");body.addView(q);gap(body,8);LinearLayout results=vertical();ScrollView scroll=new ScrollView(this);scroll.addView(results);Button go=primary("Search",()->{String term=q.getText().toString().trim().toLowerCase(Locale.ROOT);results.removeAllViews();if(term.isEmpty())return;ArrayList<File> list=new ArrayList<>();collect(workspace,list);int count=0;for(File f:list){if(count>=40)break;try{String path=rel(f);String content=read(f);if(path.toLowerCase(Locale.ROOT).contains(term)||content.toLowerCase(Locale.ROOT).contains(term)){results.addView(button(path,()->edit(f)));gap(results,5);count++;}}catch(Exception ignored){}}if(count==0)results.addView(caption("No matching files"));});body.addView(go);gap(body,8);body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));}
 void edit(File f){page="Files";shell();body.addView(button("‹  Back to files",()->files()));body.addView(mono(rel(f),16));EditText e=field("","Code");e.setTypeface(android.graphics.Typeface.MONOSPACE);e.setTextSize(14);e.setBackground(shape(AstryxTokens.CODE,line,8));e.setGravity(Gravity.TOP);e.setHorizontallyScrolling(true);e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);e.setTypeface(android.graphics.Typeface.MONOSPACE);try{if(f.exists())e.setText(read(f));}catch(Exception x){toast(x.getMessage());}addSyntax(e);body.addView(e,new LinearLayout.LayoutParams(-1,0,1));body.addView(primary("Save file",()->{try{write(f,e.getText().toString());toast("Saved");}catch(Exception x){toast(x.getMessage());}}));body.addView(button("Export file",()->{if(!f.exists()){toast("Save first");return;}exporting=f;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/octet-stream");i.putExtra(Intent.EXTRA_TITLE,f.getName());startActivityForResult(i,EXPORT);}));if(f.getName().endsWith(".html"))body.addView(button("Preview HTML (scripts off)",()->{shell();WebView web=new WebView(this);web.getSettings().setJavaScriptEnabled(false);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.getSettings().setBlockNetworkLoads(true);body.addView(web,new LinearLayout.LayoutParams(-1,0,1));web.loadDataWithBaseURL(null,e.getText().toString(),"text/html","UTF-8",null);}));}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(result!=RESULT_OK||data==null)return;try{if(req==EXPORT_PROJECT){ArrayList<File> list=new ArrayList<>();collect(workspace,list);try(java.util.zip.ZipOutputStream zip=new java.util.zip.ZipOutputStream(getContentResolver().openOutputStream(data.getData()))){for(File f:list){zip.putNextEntry(new java.util.zip.ZipEntry(rel(f)));Files.copy(f.toPath(),zip);zip.closeEntry();}}toast("Workspace exported");}else if(req==PICK){String name="imported.txt";try(android.database.Cursor c=getContentResolver().query(data.getData(),null,null,null,null)){if(c!=null&&c.moveToFirst()){int idx=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);if(idx>=0)name=c.getString(idx);}}File f=safe(name);if(f.exists())throw new IOException("File already exists");try(InputStream in=getContentResolver().openInputStream(data.getData())){byte[] bytes=limited(in,250000);write(f,new String(bytes,StandardCharsets.UTF_8));}files();}else if(req==EXPORT&&exporting!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){Files.copy(exporting.toPath(),out);}toast("Exported");}}catch(Exception e){toast(e.getMessage());}}
 byte[] limited(InputStream in,int limit)throws Exception{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new IOException("Size limit exceeded");out.write(b,0,n);}return out.toByteArray();}
 void runAgent() {
    if (busy) return;
    String question = prompt.getText().toString().trim();
    if (question.isEmpty()) return;
    if (base.isEmpty() || model.isEmpty()) {
        toast("Configure an API endpoint and model in Settings");
        return;
    }
    String message = "Send your prompt, recent history and up to 40,000 characters of project context "
            + "to your configured model provider? The agent may read up to four additional tool results.";
    if (integrations.teamEnabled()) message += "\n\nParallel agents make up to three additional model calls.";
    if (integrations.activeMcp() != null) message += "\n\nThe model will see the MCP catalog. "
            + "Every proposed MCP call requires approval before its arguments leave the app.";
    if (!integrations.contextAttachment().isEmpty()) message += "\n\nYour attached connector response is included.";
    new AlertDialog.Builder(this).setTitle("Start coding session").setMessage(message)
            .setPositiveButton("Send", (dialog, which) -> startSession(question))
            .setNegativeButton("Cancel", null).show();
 }
 void startSession(String question) {
    try {
        activeSession = new AgentSession(this, question);
        history.put(msg("user", question));
        persistHistory();
    } catch (Exception error) {
        activeSession = null;
        toast(error.getMessage());
        return;
    }
    integrations.clearAttachment();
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
    if (pendingToolApproval != null) pendingToolApproval.dismiss();
    if (send != null) send.setEnabled(false);
 }
 void endSession(AgentSession session, String message) {
    if (isDestroyed() || activeSession != session) return;
    activeSession = null;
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
 void finishReply(String reply, boolean requestAllowsEdits){busy=false;try{String r=reply.trim();if(r.startsWith("```")){r=r.substring(r.indexOf('\n')+1,r.lastIndexOf("```"));}JSONObject obj=new JSONObject(r);history.put(msg("assistant",obj.optString("summary",reply)));persistHistory();home();JSONArray edits=obj.optJSONArray("edits");if(requestAllowsEdits&&edits!=null&&edits.length()>0)review(edits,0);}catch(Exception e){try{history.put(msg("assistant",reply));persistHistory();}catch(Exception ignored){}home();}}
 void review(JSONArray a,int i){if(i>=a.length()||i>=20)return;try{JSONObject item=a.getJSONObject(i);File f=safe(item.getString("path"));String content=item.getString("content");if(content.length()>250000)throw new IOException("Edit exceeds size limit");ScrollView sc=new ScrollView(this);boolean existed=f.exists();String before=existed?read(f):"";TextView t=mono((existed?"CURRENT FILE":"NEW FILE")+"\n"+before+"\n\nPROPOSED FULL CONTENT\n"+content,13);t.setTextColor(fg);sc.setBackgroundColor(bg);t.setTextIsSelectable(true);sc.addView(t);new AlertDialog.Builder(this).setTitle("Approve edit: "+rel(f)).setView(sc).setPositiveButton("Apply",(d,w)->{try{if(f.exists()!=existed||(existed&&!read(f).equals(before)))throw new IOException("File changed after review. Ask for a fresh edit.");if(existed){File backup=new File(getFilesDir(),"edit-backups/"+projectId+"/"+rel(f));backup.getParentFile().mkdirs();Files.copy(f.toPath(),backup.toPath(),StandardCopyOption.REPLACE_EXISTING);}write(f,content);toast("Saved "+rel(f));}catch(Exception e){toast(e.getMessage());}review(a,i+1);}).setNegativeButton("Skip",(d,w)->review(a,i+1)).setNeutralButton("Stop",null).show();}catch(Exception e){toast("Invalid edit skipped");review(a,i+1);}}
 void toast(String s){Toast.makeText(this,s==null?"Error":s,Toast.LENGTH_LONG).show();}
}