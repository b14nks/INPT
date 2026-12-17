package dev.quietkeys.input;

import android.inputmethodservice.InputMethodService;
import android.content.SharedPreferences;
import android.view.*;
import android.view.inputmethod.*;
import android.text.InputType;
import android.os.Vibrator;
import android.os.VibrationEffect;
import java.util.*;

public class Keyboard extends InputMethodService {
    Board board;
    volatile Engine engine;
    SharedPreferences prefs;
    boolean assist,numbers,shift,locked,symbols,extra;
    String typed="",original="",replacement="",swiped="";
    List<String> alternatives;
    long lastShift;
    public void onCreate(){
        super.onCreate();
        prefs=Setup.prefs(this);
        new Thread(()->{
            try{
                engine=new Engine(getAssets().open("english.txt"));
                new android.os.Handler(getMainLooper()).post(()->{if(board!=null)refresh();});
            }catch(java.io.IOException ignored){}
        },"INPT dictionary").start();
    }
    public View onCreateInputView(){board=new Board(this);return board;}
    public boolean onEvaluateFullscreenMode(){return false;}
    public void onStartInputView(EditorInfo e,boolean restarting){
        super.onStartInputView(e,restarting);
        int type=e.inputType, kind=type&InputType.TYPE_MASK_CLASS, variation=type&InputType.TYPE_MASK_VARIATION;
        numbers=kind==InputType.TYPE_CLASS_NUMBER||kind==InputType.TYPE_CLASS_PHONE||kind==InputType.TYPE_CLASS_DATETIME;
        assist=kind==InputType.TYPE_CLASS_TEXT&&(type&InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)==0
            &&(variation==0||variation==InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE||variation==InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE
            ||variation==InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT||variation==InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT);
        clear();locked=extra=false;symbols=numbers;lastShift=0;
        InputConnection ic=getCurrentInputConnection();
        shift=assist&&ic!=null&&ic.getCursorCapsMode(type)!=0;
        if(board!=null){board.settings=false;board.build();refresh();}
    }
    public void onFinishInputView(boolean finishing){
        clear();if(board!=null){board.stop();board.suggest(Collections.emptyList());}
        super.onFinishInputView(finishing);
    }
    public void onFinishInput(){clear();super.onFinishInput();}
    void clear(){typed=original=replacement=swiped="";alternatives=null;}
    boolean swipeEnabled(){return assist&&!symbols&&engine!=null&&prefs.getBoolean("swipe",true);}
    void buzz(){
        if(prefs.getBoolean("buzz",false)){
            Vibrator v=getSystemService(Vibrator.class);
            if(v!=null&&v.hasVibrator())v.vibrate(VibrationEffect.createOneShot(12,VibrationEffect.DEFAULT_AMPLITUDE));
        }
    }
    static String casing(String pattern,String suggestion){
        if(pattern.isEmpty()||suggestion.isEmpty())return suggestion;
        if(pattern.length()>1&&pattern.equals(pattern.toUpperCase(Locale.US)))return suggestion.toUpperCase(Locale.US);
        if(Character.isUpperCase(pattern.charAt(0)))return Character.toUpperCase(suggestion.charAt(0))+suggestion.substring(1);
        return suggestion;
    }
    void refresh(){
        if(board==null||board.settings)return;
        List<String> out=new ArrayList<>();
        if(assist&&!symbols&&engine!=null){
            if(alternatives!=null)out.addAll(alternatives);
            else if(!original.isEmpty())out.addAll(Arrays.asList("↶ "+original,"the","and"));
            else if(typed.isEmpty()){
                InputConnection ic=getCurrentInputConnection();
                CharSequence prev=ic==null?null:ic.getTextBeforeCursor(32,0);
                String s=prev==null?"":prev.toString().toLowerCase(Locale.US);
                if(s.endsWith("the "))out.addAll(Arrays.asList("park","way","time"));
                else if(s.endsWith("see "))out.addAll(Arrays.asList("me","you","it"));
                else if(s.endsWith("you "))out.addAll(Arrays.asList("are","at","can"));
                else if(s.endsWith("on "))out.addAll(Arrays.asList("my","the","it"));
                else out.addAll(Arrays.asList("I","the","and"));
            }else for(String choice:engine.choices(typed.toLowerCase(Locale.US)))out.add(casing(typed,choice));
        }
        board.suggest(out);
    }
    boolean matches(InputConnection ic,String suffix){
        if(!assist||suffix.isEmpty()||!android.text.TextUtils.isEmpty(ic.getSelectedText(0)))return false;
        CharSequence before=ic.getTextBeforeCursor(suffix.length(),0);
        return before!=null&&suffix.contentEquals(before);
    }
    boolean replace(InputConnection ic,String old,String text){
        if(!matches(ic,old))return false;
        ic.beginBatchEdit();
        try{
            if(!ic.deleteSurroundingText(old.length(),0))return false;
            return ic.commitText(text,1);
        }finally{ic.endBatchEdit();}
    }
    void choose(int index,String word){
        InputConnection ic=getCurrentInputConnection();
        if(ic==null||word.isEmpty())return;
        if(index==0&&!original.isEmpty()){key("Delete");return;}
        if(!swiped.isEmpty())replace(ic,swiped,word+" ");
        else if(!typed.isEmpty())replace(ic,typed,word+" ");
        else ic.commitText(casing(shift?"A":"",word)+" ",1);
        clear();lower();refresh();
    }
    void lower(){if(shift&&!locked){shift=false;board.labels();}}
    void swipe(float[] points){
        if(!swipeEnabled())return;
        InputConnection ic=getCurrentInputConnection();if(ic==null)return;
        List<String> hits=engine.swipe(points);if(hits.isEmpty())return;
        clear();alternatives=new ArrayList<>();
        for(String hit:hits)alternatives.add(casing(locked?"AA":shift?"A":"",hit));
        swiped=alternatives.get(0)+" ";
        CharSequence prev=ic.getTextBeforeCursor(1,0);
        boolean space=prev!=null&&prev.length()>0&&Character.isLetterOrDigit(prev.charAt(0));
        ic.commitText((space?" ":"")+swiped,1);lower();refresh();
    }
    void key(String key){
        InputConnection ic=getCurrentInputConnection();if(ic==null)return;
        if(key.equals("Shift")){
            long now=android.os.SystemClock.uptimeMillis();
            locked=!locked&&shift&&now-lastShift<380;shift=locked||!shift;lastShift=now;board.labels();return;
        }
        if(key.equals("?123")||key.equals("ABC")||key.equals("More")){
            if(key.equals("More"))extra=!extra;
            else{symbols=!symbols;extra=false;}
            board.build();refresh();return;
        }
        if(key.equals("Delete")){
            String prefix="";
            if(!typed.isEmpty()&&matches(ic,typed)){
                prefix=typed.substring(0,typed.length()-1);
                ic.deleteSurroundingText(1,0);
            }else if(original.isEmpty()||!replace(ic,replacement,original))sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
            clear();typed=prefix;refresh();return;
        }
        if(key.equals("Enter")){
            if(!sendDefaultEditorAction(true))sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
            clear();refresh();return;
        }
        String text=key.equals("Space")?" ":key;
        if(assist&&text.length()==1&&Character.isLetter(text.charAt(0))){
            String prefix=matches(ic,typed)?typed:"";
            clear();
            if(shift)text=text.toUpperCase(Locale.US);
            ic.commitText(text,1);
            typed=prefix+text;
            if(typed.length()>24)typed="";
            lower();
        }else{
            String old=typed,previousSwipe=swiped;clear();
            boolean done=false;
            if(assist&&!old.isEmpty()&&engine!=null&&prefs.getBoolean("correct",true)&&" .,!?:".contains(text)
                &&old.substring(1).equals(old.substring(1).toLowerCase(Locale.US))){
                String target=casing(old,engine.correct(old.toLowerCase(Locale.US)));
                if(!target.equals(old)&&replace(ic,old,target+text)){
                    original=old;replacement=target+text;done=true;
                }
            }
            if(!done&&!previousSwipe.isEmpty()&&".,!?".contains(text))done=replace(ic,previousSwipe,previousSwipe.trim()+text);
            if(!done)ic.commitText(text,1);
            if(assist&&text.equals(" ")&&!locked){
                shift=ic.getCursorCapsMode(getCurrentInputEditorInfo().inputType)!=0;board.labels();
            }
        }
        refresh();
    }
    public void onUpdateSelection(int a,int b,int start,int end,int cs,int ce){
        super.onUpdateSelection(a,b,start,end,cs,ce);
        if(!assist||board==null)return;
        String check=!typed.isEmpty()?typed:!replacement.isEmpty()?replacement:swiped;
        InputConnection ic=getCurrentInputConnection();
        if(!check.isEmpty()&&(start!=end||ic==null||!matches(ic,check))){clear();refresh();}
    }
}
