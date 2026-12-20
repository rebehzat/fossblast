package io.github.rebehzat.fossblast;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.os.Build;
import android.os.SystemClock;
import android.view.*;
import android.widget.FrameLayout;
import android.view.accessibility.AccessibilityNodeInfo;
import static io.github.rebehzat.fossblast.Studio.*;

/** Draws one scene with semantic Android controls on top of the canvas. */
final class GameView extends FrameLayout {
    enum Page { PLAY, PAUSE, HELP, CONFIRM, OVER }
    private final GameActivity host;
    private final Studio art = new Studio();
    private final Chimes chimes;
    Game game;
    Page page;
    private Page beforeHelp;
    private Bitmap background;
    private final Rect bars = new Rect();
    float unit, left, top, header, scores, board, tray, hint, middle;
    private final int slop;
    private int pointer = -1, held = -1, choice = -1;
    private float downX, downY, fx, fy;
    private boolean dragging;
    private int targetX, targetY;
    private boolean valid;
    private final boolean[] playable = new boolean[3];
    private final Pieces.Shape[] hand = new Pieces.Shape[3];
    private String message;
    private long messageUntil;
    private long movedAt;
    private Game.Move last;
    private Pieces.Shape placed;
    private int placedX, placedY;
    private boolean fresh, ended;
    private String scoreText, bestText, linesText, reward;
    private final Runnable finishRun = () -> {
        if (game.over() && page == Page.PLAY) {
            setPage(Page.OVER);
            playEnd();
        }
    };

    GameView(GameActivity host, Game game, Chimes chimes) {
        super(host);
        this.host=host;
        this.game=game;
        this.chimes=chimes;
        slop = ViewConfiguration.get(host).getScaledTouchSlop();
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        page = game.over() ? Page.OVER : game.paused ? Page.PAUSE : Page.PLAY;
        syncHand();
    }

    private void playEnd() { if (game.sound) chimes.play(Chimes.REST,0); }

    private void syncHand() {
        for (int i=0;i<3;i++) {
            hand[i]=game.piece(i);
            playable[i]=game.playable(i);
        }
        ended=!playable[0] && !playable[1] && !playable[2];
        scoreText=Long.toString(game.score);
        bestText=Long.toString(game.best);
        linesText=Long.toString(game.lines);
    }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        Rect b = new Rect(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
        if (Build.VERSION.SDK_INT>=28 && insets.getDisplayCutout()!=null) {
            DisplayCutout dc = insets.getDisplayCutout();
            b.top=Math.max(b.top,dc.getSafeInsetTop());
            b.bottom=Math.max(b.bottom,dc.getSafeInsetBottom());
            b.left=Math.max(b.left,dc.getSafeInsetLeft());
            b.right=Math.max(b.right,dc.getSafeInsetRight());
        }
        if (!b.equals(bars)) { bars.set(b); layoutScene(); }
        return insets;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        layoutScene();
    }

    private void layoutScene() {
        int w=getWidth()-bars.left-bars.right, h=getHeight()-bars.top-bars.bottom;
        if (w<=0 || h<=0) return;
        resetTouch();
        unit=Math.min(Math.min(w/400f,h/704f),getResources().getDisplayMetrics().density*1.65f);
        float height=Math.min(945,h/unit);
        float extra=height-704;
        top=bars.top+(h-height*unit)/2;
        left=bars.left+(w-400*unit)/2;
        middle=height/2;
        header=36+extra*.09f;
        scores=111+extra*.23f;
        board=160+extra*.39f;
        tray=603+extra*.72f;
        hint=685+extra*.82f;
        background=art.scenery(getWidth(), getHeight(),left,top,unit,board,tray);
        controls();
    }

    private float slotCenter(int i) { return 76 + 124*i; }

    private void resetTouch() {
        pointer=-1;
        held=-1;
        dragging=false;
        valid=false;
        invalidate();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) resetTouch();
    }

    private void setPage(Page next) {
        if (ended) next=Page.OVER;
        resetTouch();
        removeCallbacks(finishRun);
        choice=-1;
        message=null;
        last=null;
        page=next;
        game.paused=next!=Page.PLAY && next!=Page.OVER;
        host.persist(game);
        controls();
    }

    void suspend() {
        setPage(game.over() ? Page.OVER : Page.PAUSE);
    }

    void shutdown() { removeCallbacks(finishRun); }

    boolean back() {
        if (page==Page.CONFIRM) setPage(Page.PAUSE);
        else if (page==Page.HELP) setPage(beforeHelp);
        else if (page==Page.PLAY) {
            if (choice>=0 || pointer>=0) { choice=-1; resetTouch(); controls(); }
            else suspend();
        } else return false;
        return true;
    }

    private void startOver() {
        game=game.restart(host.newSeed());
        syncHand();
        setPage(Page.PLAY);
    }

    private void help() { beforeHelp=page; setPage(Page.HELP); }

    // All buttons also support keyboard focus, switch access and accessibility ACTION_CLICK.
    private final class Action extends View {
        final Runnable task;
        Action(String desc, Runnable task) {
            super(host);
            this.task=task;
            setContentDescription(desc);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setClickable(task!=null);
            setFocusable(task!=null);
            setSoundEffectsEnabled(false);
            setWillNotDraw(false);
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
            super.onInitializeAccessibilityNodeInfo(n);
            n.setClassName(task==null ? "android.widget.TextView" : "android.widget.Button");
        }
        @Override public boolean performClick() {
            if (task==null || getParent()==null) return false;
            super.performClick();
            task.run();
            return true;
        }
        @Override protected void onDraw(Canvas c) {
            if (isPressed() || isFocused()) {
                art.on(c);
                float r=10*unit;
                if (isPressed()) art.box(0,0,getWidth(),getHeight(),r,0x24ffffff);
                if (isFocused()) art.outline(unit,unit,getWidth()-unit,getHeight()-unit,r,2*unit,ICE);
            }
        }
    }

    private void add(String desc,float x,float y,float w,float h,Runnable task) {
        LayoutParams lp=new LayoutParams(Math.round(w*unit),Math.round(h*unit), Gravity.TOP|Gravity.LEFT);
        lp.leftMargin=Math.round(left+(x-w/2)*unit);
        lp.topMargin=Math.round(top+(y-h/2)*unit);
        addView(new Action(desc,task),lp);
    }

    private void controls() {
        if (unit==0) return;
        removeAllViews();
        if (page==Page.PLAY) {
            if (ended) { invalidate(); return; }
            add("How to play",302,header,52,54,this::help);
            add("Pause and settings",357,header,52,54,this::suspend);
            add("Score "+scoreText+". Best "+bestText+". Lines "+linesText+". Combo "+game.combo,
                200,scores,366,72,null);
            for (int i=0;i<3;i++) {
                final int slot=i;
                Pieces.Shape s=hand[i];
                if (s==null) continue;
                String name=NAMES[game.color(i)]+" "+s.name+", "+s.w+" wide by "+s.h+" tall";
                add(name+(playable[i] ? (choice==i ? ", selected" : "") : ", no space yet"),
                    slotCenter(i),tray,122,128,()->select(slot));
            }
            if (choice>=0) {
                for (int j=0;j<64;j++) {
                    final int x=j%8, y=j/8;
                    if (game.fits(choice,x,y)) {
                        int n=Integer.bitCount(game.preview(choice,x,y));
                        add("Place with top left at row "+(y+1)+", column "+(x+1)+
                            (n>0 ? ". Clears "+n+(n==1?" line":" lines") : ""),
                            46+x*44, board+22+y*44,44,44,()->commit(choice,x,y));
                    }
                }
            } else {
                StringBuilder map=new StringBuilder("Board. Occupied columns by row.");
                for (int y=0;y<8;y++) {
                    map.append(" Row ").append(y+1).append(", ");
                    boolean empty=true;
                    for (int x=0;x<8;x++) if (game.cells[y*8+x]!=0) {
                        map.append(x+1).append(", ");
                        empty=false;
                    }
                    if (empty) map.append("empty. ");
                }
                add(map.toString(),200,board+176,352,352,null);
            }
        } else {
            dialog(null);
        }
        invalidate();
    }

    private void tell(String text) {
        message=text;
        messageUntil=SystemClock.uptimeMillis()+1800;
        announceForAccessibility(text);
        postInvalidateDelayed(1810);
        invalidate();
    }

    private void select(int slot) {
        if (slot<0 || slot>2 || hand[slot]==null) return;
        if (!playable[slot]) { tell("No space for this piece yet"); return; }
        message=null;
        choice=choice==slot ? -1 : slot;
        controls();
        if (choice>=0) announceForAccessibility("Choose a dot for the top left of the piece.");
    }

    private void commit(int slot,int x,int y) {
        if (page!=Page.PLAY) return;
        long before=game.dealt();
        Pieces.Shape piece=game.piece(slot);
        Game.Move result=game.place(slot,x,y);
        if (result==null) { tell("Choose a highlighted dot"); return; }
        choice=-1;
        message=null;
        last=result;
        placed=piece;
        placedX=x; placedY=y;
        fresh=before!=game.dealt();
        movedAt=SystemClock.uptimeMillis();
        int n=Integer.bitCount(last.mask);
        reward=(n>1 ? n+" LINES   " : n==1 ? "LINE   " : "")+"+"+last.points+
            (game.combo>1 ? "   ×"+game.combo+" COMBO" : "");
        syncHand();
        host.persist(game);
        controls();
        announceForAccessibility(reward+". Score "+scoreText);
        if (game.haptics) performHapticFeedback(n>0 && Build.VERSION.SDK_INT>=30
            ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.KEYBOARD_TAP);
        if (game.sound) chimes.play(n==0 ? Chimes.PLUCK :
            (n>1 || game.combo>1) ? Chimes.BLOOM : Chimes.SWEEP,game.combo);
        if (ended) postDelayed(finishRun,ValueAnimator.areAnimatorsEnabled() ? 760 : 0);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int action=e.getActionMasked();
        if (action==MotionEvent.ACTION_DOWN) {
            resetTouch();
            if (page!=Page.PLAY || ended || unit<=0) return super.dispatchTouchEvent(e);
            float x=(e.getX()-left)/unit, y=(e.getY()-top)/unit;
            int slot=(int)Math.floor((x-14)/124);
            if (slot>=0 && slot<3 && Math.abs(y-tray)<68 && hand[slot]!=null) held=slot;
            else if (x<24 || x>=376 || y<board || y>=board+352) return super.dispatchTouchEvent(e);
            pointer=e.getPointerId(0);
            downX=e.getX(); downY=e.getY();
            fx=x; fy=y;
            return true;
        }
        if (pointer<0) return super.dispatchTouchEvent(e);
        int i=e.findPointerIndex(pointer);
        if (action==MotionEvent.ACTION_CANCEL || action==MotionEvent.ACTION_POINTER_DOWN ||
                action==MotionEvent.ACTION_POINTER_UP || i<0 || e.getPointerCount()!=1) {
            resetTouch();
            return true;
        }
        fx=(e.getX(i)-left)/unit; fy=(e.getY(i)-top)/unit;
        if (Math.hypot(e.getX(i)-downX,e.getY(i)-downY)>slop) dragging=true;
        if (held>=0 && dragging) aim();
        if (action==MotionEvent.ACTION_UP) {
            int slot=held;
            boolean drop=dragging && valid;
            boolean tap=!dragging;
            resetTouch();
            if (drop) commit(slot,targetX,targetY);
            else if (tap && slot>=0) select(slot);
            else if (tap && choice>=0 && fx>=24 && fx<376 && fy>=board && fy<board+352)
                commit(choice,(int)((fx-24)/44),(int)((fy-board)/44));
            else if (tap && choice<0) tell("Choose a piece below");
            else if (slot>=0 && !playable[slot]) tell("No space for this piece yet");
            else if (slot>=0 && fy>board && fy<board+373 && fx>=24 && fx<=376)
                tell("Move until the edges light up");
        }
        invalidate();
        return true;
    }

    private float lift(Pieces.Shape s) { return 28 + s.h*22; }

    private void aim() {
        Pieces.Shape s=hand[held];
        float x=(fx-24)/44-s.w*.5f;
        float y=(fy-lift(s)-board)/44-s.h*.5f;
        targetX=Math.max(0, Math.min(8-s.w, Math.round(x)));
        targetY=Math.max(0, Math.min(8-s.h, Math.round(y)));
        valid=fx>=7 && fx<=393 && fy>=board && fy<=board+408 &&
            y>=-s.h*.5f-.5f && y<=8-s.h+.66f && game.fits(held,targetX,targetY);
    }

    @Override protected void onDraw(Canvas c) {
        if (background==null) return;
        c.drawBitmap(background,0,0,null);
        c.save();
        c.translate(left,top);
        c.scale(unit,unit);
        art.on(c);
        long now=SystemClock.uptimeMillis();
        long age=last==null ? 2000 : now-movedAt;
        if (!ValueAnimator.areAnimatorsEnabled()) age=2000;
        art.title(header);
        art.menuIcon(302,header,true);
        art.menuIcon(357,header,false);
        art.crown(46,scores-14);
        art.caps("BEST",82,scores-14,GOLD);
        art.label(bestText,67,scores+12,23,WHITE,STRONG,97);
        for (int i=-1;i<=1;i++) art.line(302,scores-14+i*5,316,scores-14+i*5,2.4f,ICE);
        art.caps("LINES",350,scores-14,ICE);
        art.label(linesText,333,scores+12,23,WHITE,STRONG,97);
        art.caps("SCORE",200,scores-25,SOFT);
        float bump=age<210 ? (float)Math.sin(age*Math.PI/210)*4 : 0;
        art.label(scoreText,200,scores+9,47+bump,WHITE,STRONG,148);
        for (int i=0;i<64;i++) {
            float x=24+(i%8)*44,y=board+(i/8)*44;
            if (game.cells[i]>0) {
                float d=44;
                if (age<210 && x>=24+placedX*44 && y>=board+placedY*44) {
                    for (int j=0;j<placed.x.length;j++)
                        if (i%8==placedX+placed.x[j] && i/8==placedY+placed.y[j]) {
                            d+=3.4f*(float)Math.sin(age*Math.PI/210);
                            break;
                        }
                }
                art.tile(x+22-d/2,y+22-d/2,d,game.cells[i],1);
            }
            if (choice>=0 && !dragging && game.fits(choice,i%8,i/8)) {
                art.dot(x+22,y+22,6,0xff121938);
                art.dot(x+22,y+22,4,ICE);
            }
        }
        if (age<220 && last.mask==0) {
            float t=age/220f;
            for (int i=0;i<placed.x.length;i++) {
                float x=24+(placedX+placed.x[i])*44, y=board+(placedY+placed.y[i])*44;
                art.box(x+1,y+1,x+43,y+42,7,alpha(0x75ffffff,1-t));
            }
        }
        for (int i=0;i<3;i++) {
            Pieces.Shape s=hand[i];
            float cx=slotCenter(i);
            if (s==null) {
                art.star(cx,tray,6,0x538392c9);
                continue;
            }
            if (choice==i && !dragging) {
                art.box(cx-57,tray-59,cx+57,tray+59,18,0x263ff1dd);
                art.outline(cx-57,tray-59,cx+57,tray+59,18,1.8f,ICE);
            }
            float size=Math.min(28,108f/Math.max(s.w,s.h));
            if (fresh && age<300) {
                float t=Math.max(0, Math.min(1,(age-i*32)/225f));
                size*=1-(float)Math.pow(1-t,3)*.65f;
            }
            float opacity=dragging && held==i ? .21f : playable[i] ? 1 : .38f;
            art.shape(s,cx-s.w*size/2,tray-s.h*size/2,size,game.color(i),opacity);
        }
        String advice=message!=null && now<messageUntil ? message :
                choice>=0 ? "Tap a dot for the piece’s top left" :
                game.combo>0 ? "×"+game.combo+" combo   ·   Next line bonus ×"+(game.combo+1) :
                game.score==0 ? "Drag a piece, or tap one to see where it fits" :
                "Fill a row or column to clear it";
        art.label(advice,200,hint,14,choice>=0 || game.combo>0 ? ICE : SOFT,MED,362);
        if (age<(last!=null && last.mask==0 ? 480 : 790)) {
            celebration(c,age);
            postInvalidateOnAnimation();
        }
        if (dragging && held>=0) drawDrag();
        if (page!=Page.PLAY) {
            c.drawColor(0xc1050820);
            dialog(c);
        }
        c.restore();
    }

    private void drawDrag() {
        Pieces.Shape s=hand[held];
        int color=game.color(held);
        if (!valid) {
            art.shape(s,fx-s.w*22,fy-lift(s)-s.h*22,44,color,.77f);
            return;
        }
        int mask=game.preview(held,targetX,targetY);
        for (int i=0;i<64;i++) if (Game.cleared(mask,i)) {
            float x=24+i%8*44, y=board+i/8*44;
            art.box(x+1,y+1,x+43,y+43,7,0x55ffffff);
            art.outline(x+1,y+1,x+43,y+43,7,1.8f,WHITE);
        }
        float x=24+targetX*44,y=board+targetY*44;
        for (int i=0;i<s.x.length;i++) {
            float xx=x+s.x[i]*44, yy=y+s.y[i]*44;
            art.box(xx,yy,xx+44,yy+44,8,alpha(TINT[color],.7f));
            art.outline(xx,yy,xx+44,yy+44,8,2,WHITE);
        }
        art.shape(s,x,y-4,44,color,.94f);
    }

    private void celebration(Canvas c,long age) {
        int n=Integer.bitCount(last.mask);
        if (n>0 && age<630) {
            for (int i=0;i<64;i++) if (Game.cleared(last.mask,i)) {
                int tint=last.beforeClear[i];
                float cx=46+i%8*44, cy=board+22+i/8*44;
                float t=Math.max(0,(age-11*((i%8)+(i/8)))/460f);
                if (t>=1) continue;
                if (t<.53f) {
                    float d=44*(1+Math.min(.1f,t*.7f)-Math.max(0,t-.16f)*2.95f);
                    art.tile(cx-d/2,cy-d/2,d,tint,1);
                    art.box(cx-d/2,cy-d/2,cx+d/2,cy+d/2,d*.17f,alpha(0xecffffff,1-t));
                }
                for (int k=0;k<4;k++) {
                    double a=i*19.73+k*1.571;
                    float dist=(35+((i*7+k*9)%35))*t;
                    float x=cx+(float)Math.cos(a)*dist, y=cy+(float)Math.sin(a)*dist+58*t*t-42*t;
                    float size=(k+3)*(1-t);
                    if (k==0) art.star(x,y,size*3,alpha(WHITE,1-t*t));
                    else {
                        c.save();
                        c.rotate(i*9+t*225,x,y);
                        art.box(x-size,y-size,x+size,y+size,1.8f,alpha(TINT[tint],1-t*t));
                        c.restore();
                    }
                }
            }
        }
        float t=Math.min(1,age/(n==0 ? 475f : 785f));
        float a=Math.min(1,(1-t)*3);
        float x=n==0 ? Math.max(50, Math.min(350,24+(placedX+placed.w*.5f)*44)) : 200;
        float y=n==0 ? board+placedY*44-4-29*t : board+177-43*t;
        if (n==0) {
            art.label(reward,x,y+1.5f,21,alpha(0xff08112c,a),STRONG,80);
            art.label(reward,x,y,21,alpha(WHITE,a),STRONG,80);
        } else {
            float w=game.combo>1 ? 139 : 78;
            art.box(x-w,y-22,x+w,y+22,22,alpha(0xf2111637,a));
            art.outline(x-w,y-22,x+w,y+22,22,1.4f,alpha(ICE,a));
            art.label(reward,x,y,19,alpha(WHITE,a),STRONG,w*2-24);
        }
    }

    private void button(Canvas c,String label,float dy,boolean primary,Runnable task) {
        float y=middle+dy;
        if (c==null) {
            add(label,200,y,288,54,task);
            return;
        }
        art.box(56,y-25,344,y+27,15,primary ? 0xff187c91 : 0xff0f143a);
        art.box(56,y-26,344,y+23,15,primary ? ICE : 0xff313c70);
        art.label(label,200,y-1,18,primary ? 0xff0e2445 : WHITE,BOLD,256);
    }

    private void toggle(Canvas c,String label,float dy,boolean value,Runnable task) {
        float y=middle+dy;
        if (c==null) {
            add(label+(value ? " on" : " off"),200,y,288,55,task);
            return;
        }
        art.box(56,y-25,344,y+25,14,0xff252e59);
        art.label(label,113,y,17,WHITE,BOLD,106);
        art.label(value ? "On" : "Off",244,y,15,value ? ICE : SOFT,MED,48);
        art.box(275,y-13,324,y+13,13,value ? ICE : 0xff657093);
        art.dot(value ? 311 : 288,y,10,value ? 0xff142047 : WHITE);
    }

    // One source of bounds and labels for the visible dialog and its accessibility tree.
    private void dialog(Canvas c) {
        int half=page==Page.HELP ? 291 : page==Page.PAUSE ? 246 : 184;
        String title=page==Page.PAUSE ? "Paused" : page==Page.OVER ? "Run complete" :
                     page==Page.HELP ? "How to play" : "Start over?";
        float y=middle-half;
        if (c!=null) {
            art.box(30,y+5,370,middle+half+6,30,0xff080c28);
            art.box(30,y,370,middle+half,30,0xff191f46);
            art.outline(30,y,370,middle+half,30,1.4f,0xff59639f);
            art.label(title,200,y+46,30,WHITE,STRONG,300);
        } else add(title,200,y+46,300,48,null);
        if (page==Page.PAUSE) {
            if (c!=null) art.caps("CLASSIC ENDLESS",200,y+83,ICE);
            toggle(c,"Sound",-92,game.sound,()->{
                game.sound=!game.sound;
                if (game.sound) chimes.play(Chimes.PLUCK,0); else chimes.hush();
                host.persist(game);
                controls();
            });
            toggle(c,"Haptics",-32,game.haptics,()->{
                game.haptics=!game.haptics;
                if (game.haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                host.persist(game);
                controls();
            });
            button(c,"Resume",54,true,()->setPage(Page.PLAY));
            button(c,"How to play",118,false,this::help);
            button(c,"Restart",182,false,()->setPage(Page.CONFIRM));
        } else if (page==Page.CONFIRM) {
            if (c!=null) {
                art.label("This ends your current run.",200,y+109,17,SOFT,MED,296);
                art.label("Your best score stays.",200,y+136,17,SOFT,MED,296);
            } else add("This ends your current run. Your best score stays.",200,y+120,290,60,null);
            button(c,"Keep playing",46,true,()->setPage(Page.PLAY));
            button(c,"Start a new run",112,false,this::startOver);
        } else if (page==Page.OVER) {
            String result="Best  "+bestText+"     ·     Lines  "+linesText;
            if (c!=null) {
                art.label("No remaining piece fits.",200,y+86,17,SOFT,MED,280);
                art.label(scoreText,200,y+153,51,WHITE,STRONG,268);
                art.label(result,200,y+204,17,GOLD,BOLD,290);
            } else add("No remaining piece fits. Score "+scoreText+". "+result,200,y+148,290,148,null);
            button(c,"Play again",110,true,this::startOver);
        } else {
            String[][] rules={
                {"Place a piece", "Drag it above your finger, or tap it", "then tap a dot for its top left."},
                {"Make a line", "A full row or column disappears.", "Crossing lines clear together."},
                {"Count your points", "Each tile earns 1. One line adds 10,", "two add 40, three add 90 (10 × lines²)."},
                {"Build a combo", "Clear on consecutive moves to", "multiply the line bonus by your streak."},
                {"Play at your pace", "Use all three to draw again. Play ends", "only when no remaining piece fits."}
            };
            for (int i=0;i<rules.length;i++) {
                float line=y+96+i*80;
                String[] group=rules[i];
                if (c!=null) {
                    art.label(group[0],200,line,17,ICE,BOLD,294);
                    art.label(group[1],200,line+24,15,SOFT,MED,302);
                    art.label(group[2],200,line+44,15,SOFT,MED,302);
                } else add(String.join(" ",group),200,line+22,300,70,null);
            }
            button(c,"Got it",232,true,()->setPage(beforeHelp));
        }
    }
}
