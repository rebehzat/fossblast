package io.github.rebehzat.fossblast;

import android.graphics.*;
import java.util.Random;

/** Canvas artwork. Logical units are relative to a 400-unit-wide play surface. */
final class Studio {
    static final int ICE = 0xff63f5e1, WHITE = 0xfff7f8ff, SOFT = 0xffc7cfef, GOLD = 0xffffce66;
    static final int[] TINT = {0, 0xff22dccb, 0xffff9661, 0xffab7aff, 0xffff669a,
                                      0xff49b9ff, 0xffffcd43, 0xff86df62};
    private static final int[] SPECTRUM = {0xffff719d,0xffffa361,0xffffdd64,0xff85ed86,
                                            0xff52f8ec,0xff63baff,0xffbf89ff,0xffff719d};
    static int spectrum(int i) { return SPECTRUM[i%7]; }
    private final Shader rim=new SweepGradient(0,0,SPECTRUM,null);
    private final Matrix spin=new Matrix();
    private float phase;

    // Position in a continuous rainbow. Moving the shader leaves the wells and tiles still.
    private int hue(float offset) {
        float h=7*((phase+offset)%1f);
        int i=(int)h;
        return mix(SPECTRUM[i],SPECTRUM[i+1],h-i);
    }

    private Paint rainbow(float width,float opacity) {
        fill(alpha(WHITE,opacity)).setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setShader(rim);
        return p;
    }

    void aurora(float board,float tray,float cycle) {
        phase=cycle;
        spin.setRotate(360*phase);
        rim.setLocalMatrix(spin);
        c.save();
        c.translate(200,board+176);
        c.drawRoundRect(-187,-187,187,187,22,22,rainbow(10,.10f));
        c.drawRoundRect(-187,-187,187,187,22,22,rainbow(3,1));
        c.restore();

        // A travelling, braided ribbon fits the gap on both compact and tall screens.
        float gap=tray-64-(board+364),mid=board+364+gap*.5f;
        float reach=Math.min(15,Math.max(1,gap*.31f));
        for (int j=0;j<7;j++) {
            double turn=2*Math.PI*(phase*2+j*.061);
            float a=reach*(float)Math.sin(turn), b=reach*(float)Math.cos(turn);
            path.rewind();
            path.moveTo(20,mid+a);
            path.cubicTo(108,mid-b*2,139,mid+b,200,mid);
            path.cubicTo(261,mid-b,292,mid+b*2,380,mid-a);
            int tint=hue(j/7f);
            fill(alpha(tint,.52f)).setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.min(2.4f,reach*.24f+.45f));
            c.drawPath(path,p);
            dot(20,mid+a,1.5f,tint);
            dot(380,mid-a,1.5f,tint);
        }
        star(200,mid,Math.min(7,gap*.32f),WHITE);
        for (int i=0;i<3;i++) {
            float x=76+124*i;
            for (int j=0;j<7;j++) line(x-27+j*8,tray+57,x-22+j*8,tray+57,2,hue((j+i)/7f));
        }
    }

    void wake(float x,float y,float endX,float endY) {
        float curve=(float)Math.sin(phase*Math.PI*8)*10;
        for (int i=0;i<7;i++) {
            float spread=(i-3)*3;
            path.rewind();
            path.moveTo(x+spread,y);
            path.cubicTo(x+spread+curve,y+16,endX+spread-curve,endY-10,endX+spread*.42f,endY);
            fill(alpha(hue(i/7f),.76f)).setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.3f);
            c.drawPath(path,p);
        }
        star(endX,endY,5,WHITE);
    }

    void ripple(float x,float y,float t) {
        c.save();
        c.translate(x,y);
        float radius=13+100*t*(2-t);
        c.drawCircle(0,0,radius,rainbow(4-3*t,.93f*(1-t*t)));
        c.drawCircle(0,0,radius*.73f,rainbow(1.7f,.76f*(1-t)));
        c.restore();
    }

    void comet(float x,float y,boolean vertical,float t) {
        c.save();
        c.translate(x,y);
        if (vertical) c.rotate(90);
        for (int side=-1;side<=1;side+=2) {
            float head=side*169*t*(2-t);
            for (int j=0;j<7;j++) {
                float tail=side*Math.max(0,Math.abs(head)-96*t);
                float y0=(j-3)*3.2f;
                line(tail,y0,head,y0*.3f,2.7f,alpha(hue(j/7f),.89f*(1-t*t)));
            }
            star(head,0,10*(1-t),alpha(WHITE,1-t));
        }
        c.restore();
    }

    private final Shader switchRim=new LinearGradient(193,0,271,0,SPECTRUM,null,Shader.TileMode.CLAMP);

    static final String[] NAMES = {"", "Teal", "Tangerine", "Lilac", "Rose", "Azure", "Gold", "Lime"};
    static final Typeface STRONG = Typeface.create("sans-serif-black", Typeface.NORMAL);
    static final Typeface MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final Bitmap[] gems = new Bitmap[TINT.length];
    private final Paint blit = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Canvas c;

    void on(Canvas canvas) { c = canvas; }

    private Paint fill(int color) {
        p.setShader(null);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        return p;
    }

    private Paint blend(float l, float t, float r, float b, int start, int end) {
        fill(Color.WHITE);
        p.setShader(new LinearGradient(l,t,r,b,start,end, Shader.TileMode.CLAMP));
        return p;
    }

    static int alpha(int argb, float a) {
        return (argb & 0x00ffffff) | (Math.round(Color.alpha(argb) * Math.max(0, Math.min(1,a))) << 24);
    }

    private static int mix(int a, int b, float weight) {
        return Color.rgb((int)(Color.red(a)*(1-weight) + Color.red(b)*weight),
            (int)(Color.green(a)*(1-weight) + Color.green(b)*weight),
            (int)(Color.blue(a)*(1-weight) + Color.blue(b)*weight));
    }

    void box(float l, float t, float r, float b, float radius, int color) {
        c.drawRoundRect(l,t,r,b,radius,radius,fill(color));
    }

    void outline(float l, float t, float r, float b, float radius, float width, int color) {
        fill(color).setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        c.drawRoundRect(l,t,r,b,radius,radius,p);
    }

    void line(float x, float y, float x2, float y2, float width, int color) {
        fill(color).setStrokeWidth(width);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(x,y,x2,y2,p);
    }

    void dot(float x, float y, float radius, int color) { c.drawCircle(x,y,radius,fill(color)); }

    private void poly(int color, float... xy) {
        path.rewind();
        path.moveTo(xy[0], xy[1]);
        for (int i=2; i<xy.length; i+=2) path.lineTo(xy[i], xy[i+1]);
        path.close();
        c.drawPath(path,fill(color));
    }

    void star(float x, float y, float r, int color) {
        path.rewind();
        path.moveTo(x,y-r);
        path.quadTo(x+r*.12f,y-r*.12f,x+r,y);
        path.quadTo(x+r*.12f,y+r*.12f,x,y+r);
        path.quadTo(x-r*.12f,y+r*.12f,x-r,y);
        path.quadTo(x-r*.12f,y-r*.12f,x,y-r);
        c.drawPath(path,fill(color));
    }

    void label(String s, float x, float centerY, float size, int color, Typeface face, float max) {
        fill(color).setTextAlign(Paint.Align.CENTER);
        p.setTypeface(face);
        p.setTextSize(size);
        float measured = p.measureText(s);
        if (measured > max) p.setTextSize(size * max / measured);
        c.drawText(s,x,centerY - (p.ascent()+p.descent())*.5f,p);
    }

    void caps(String s, float x, float y, int color) {
        p.setLetterSpacing(.13f);
        label(s,x,y,11.5f,color,BOLD,210);
        p.setLetterSpacing(0);
    }

    void logo(float x, float y) {
        c.save();
        c.translate(x,y);
        c.scale(.69f,.69f);
        poly(0xff937eff,-28,-14,-1,1,-1,30,-28,14);
        poly(0xff6754df,-28,14,-1,1,-1,30);
        poly(0xffd0b9ff,-28,-14,-1,1,-22,-5);
        poly(0xff4cf7e6,-26,-17,0,-32,26,-17,0,-2);
        poly(0xff13bfd1,-26,-17,26,-17,0,-2);
        poly(0xffc7fffa,-26,-17,0,-32,-6,-23);
        poly(0xffffb23c,2,1,28,-14,28,14,2,30);
        poly(0xffff6a52,2,30,28,-14,28,14);
        poly(0xfffff59a,2,1,28,-14,7,7);
        star(24,-22,11,WHITE);
        c.restore();
    }

    void title(float y,boolean hyper) {
        p.setTextAlign(Paint.Align.CENTER);
        logo(39,y);
        p.setTypeface(STRONG);
        p.setTextSize(25.5f);
        p.setLetterSpacing(-.038f);
        float x = 68;
        c.drawText("FOSS", x + p.measureText("FOSS")/2, y+2, fill(WHITE));
        c.drawText("Blast", x + p.measureText("FOSS") + p.measureText("Blast")/2, y+2, fill(ICE));
        p.setLetterSpacing(.145f);
        label(hyper ? "HYPER ENDLESS" : "CLASSIC ENDLESS",x+56,y+14,10.4f,hyper ? GOLD : SOFT,BOLD,118);
        p.setLetterSpacing(0);
    }

    void modeSwitch(float y,boolean hyper) {
        box(193,y-16,271,y+18,16,0x91070e28);
        fill(ICE);
        if (!hyper) p.setShader(switchRim);
        c.drawRoundRect(193,y-16,271,y+16,16,16,p);
        box(194.5f,y-14.5f,269.5f,y+14.5f,15,0xff242550);
        if (hyper) {
            label("Classic",232,y,14,ICE,BOLD,62);
        } else {
            poly(GOLD,212,y-9,204,y+1,209,y+1,207,y+9,216,y-2,211,y-2);
            label("Hyper",239,y,14,WHITE,BOLD,47);
        }
    }

    void crown(float x, float y) {
        poly(GOLD, x-10,y-5,x-4,y-1,x,y-8,x+4,y-1,x+10,y-5,x+7,y+5,x-7,y+5);
        line(x-6,y+8,x+6,y+8,1.8f,GOLD);
        dot(x,y-8,1.6f,0xffffeead);
        dot(x-10,y-5,1.5f,0xffffeead);
        dot(x+10,y-5,1.5f,0xffffeead);
    }

    void menuIcon(float x, float y, boolean help) {
        dot(x,y+2,21,0x73050920);
        dot(x,y,21,0xff29315d);
        outline(x-20.5f,y-20.5f,x+20.5f,y+20.5f,21,1,0x458995ff);
        if (help) label("?",x,y,23,WHITE,STRONG,30);
        else {
            box(x-7,y-8,x-2,y+8,2,WHITE);
            box(x+2,y-8,x+7,y+8,2,WHITE);
        }
    }

    private void halo(float x, float y, float radius, int color) {
        fill(Color.WHITE).setShader(new RadialGradient(x,y,radius,color,color&0xffffff,Shader.TileMode.CLAMP));
        c.drawCircle(x,y,radius,p);
    }

    // The empty wells and tray are cached independently of the moving light.
    Bitmap scenery(int w, int h, float left, float top, float unit, float board, float tray, boolean hyper) {
        Bitmap bg = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        on(new Canvas(bg));
        c.drawRect(0,0,w,h,blend(0,0,0,h,0xff10132f,0xff202054));
        c.translate(left,top);
        c.scale(unit,unit);
        float bottom = (h-top)/unit;
        float l = -left/unit, r = (w-left)/unit;
        halo(380,board+90,330,0x483e65ff);
        halo(5,board+335,300,0x4c8649f9);
        halo(200,bottom+95,280,0x57349df0);
        // Folds of translucent light at the lower edge.
        poly(0x1440e8ff,l,bottom-155,260,bottom,l,bottom);
        poly(0x17548aff,l,bottom-155,65,bottom-49,260,bottom);
        poly(0x1d7b6bff,l,bottom-40,65,bottom-49,120,bottom);
        poly(0x186c83ff,r,bottom-211,r,bottom,143,bottom);
        poly(0x166564fa,r,bottom-211,312,bottom-38,143,bottom);
        poly(0x1956ffe6,r,bottom-61,312,bottom-38,241,bottom);
        if (hyper) {
            halo(50,board-53,300,0x6da633b3);
            halo(357,tray-48,260,0x6035cadf);
            halo(175,bottom+32,230,0x73c740af);
            // Narrow prismatic bands at the margins leave the play surface dark.
            for (int i=0;i<7;i++) {
                float offset=i*8;
                path.rewind();
                path.moveTo(l-10,bottom-110+offset);
                path.cubicTo(95,bottom-12+offset,315,bottom-210+offset,r+15,tray+offset);
                fill(alpha(spectrum(i),.18f)).setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(5);
                c.drawPath(path,p);
            }
            for (int j=0;j<12;j++) star(18+j*33,board-19-(j%3)*3,2+j%3,alpha(spectrum(j),.82f));
        }
        Random sky = new Random(91);
        for (int i=0; i<110; i++) {
            float x=l+sky.nextFloat()*(r-l), y=sky.nextFloat()*bottom;
            if (y>board-24 && y<board+372 && x>9 && x<391) continue;
            if (i%10==0) star(x,y,2+sky.nextFloat()*3,0x769dbafa);
            else dot(x,y,sky.nextFloat()*.85f+.35f,0x54aebefb);
        }
        box(12,board-6,388,board+370,23,0x66050724);
        c.drawRoundRect(13,board-11,387,board+363,22,22,
            blend(40,board-12,283,board+364,0xff777dd0,0xff423f88));
        box(14.5f,board-9.5f,385.5f,board+361.5f,21,0xff111535);
        box(19,board-5,381,board+357,16,0xff0a102c);
        for (int i=0;i<64;i++) {
            float x = 24+(i%8)*44, y = board+(i/8)*44;
            box(x+1.15f,y+1.15f,x+42.85f,y+42.85f,7,0xff2e3860);
            box(x+1.15f,y+1.15f,x+42.85f,y+41.6f,7,
                ((i/8+i%8)%2==0) ? 0xff253054 : 0xff212a50);
        }
        box(13,tray-64,387,tray+64,24,0x910e1334);
        outline(13,tray-64,387,tray+64,24,1,0x3e96a0ff);
        for (int x : new int[]{138,262}) line(x,tray-28,x,tray+28,1,0x426876b3);
        for (int i=1;i<TINT.length;i++) gems[i]=makeGem(TINT[i], Math.max(100, (int) (unit*53)));
        c=null;
        return bg;
    }

    private Bitmap makeGem(int tint, int res) {
        Bitmap b = Bitmap.createBitmap(res,res,Bitmap.Config.ARGB_8888);
        on(new Canvas(b));
        c.scale(res/44f,res/44f);
        int shadow = mix(tint,0xff151237,.57f);
        box(1,2.4f,43,43.8f,8,0xb0000920);
        box(1,1,43,42.4f,8,shadow);
        c.drawRoundRect(1,1,43,40,8,8,blend(11,1,34,41,mix(tint,WHITE,.38f),mix(tint,0xff391561,.28f)));
        poly(0x42ffffff,4,3.8f,40,3.8f,36,8,9,8);
        poly(0x220e002c,40,5,42,30,39,37,35,32,35,11);
        poly(0x2dffffff,3,7,8,11,8,32,3,36);
        c.drawRoundRect(5,5,39,35.6f,5.5f,5.5f,
            blend(12,5,29,35,mix(tint,Color.WHITE,.23f),tint));
        poly(0x15ffffff,5.5f,19,19,5.5f,32,5.5f,5.5f,31);
        poly(0x0cffffff,31,35,38.5f,27.5f,38.5f,18,21.5f,35);
        outline(5,5,39,35.6f,5.5f,.85f,0x37ffffff);
        line(10,6,24,6,1.6f,0x83ffffff);
        line(6.6f,10,6.6f,14,1.6f,0x64ffffff);
        dot(8.3f,7.6f,1.2f,0xafffffff);
        return b;
    }

    void tile(float x, float y, float size, int color, float opacity) {
        rect.set(x,y,x+size,y+size);
        blit.setAlpha(Math.round(255*opacity));
        c.drawBitmap(gems[color],null,rect,blit);
    }

    void shape(Pieces.Shape s, float x, float y, float size, int color, float opacity) {
        for (int i=0;i<s.x.length;i++) tile(x+s.x[i]*size,y+s.y[i]*size,size,color,opacity);
    }
}
