package com.damla.minifutbol;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;

/** A small, offline-first English course for Turkish speakers. */
public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private CourseView course;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(246,248,244));
        getWindow().setNavigationBarColor(Color.rgb(246,248,244));
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        prefs=getSharedPreferences("english_course",MODE_PRIVATE);
        course=new CourseView(); setContentView(course);
    }

    private static final String[][] LESSONS={
        {"Selamlaşma","Merhaba, nasılsın?","Hello, how are you?","İyiyim, teşekkürler.","I am fine, thank you.","Günaydın","Good morning"},
        {"Kendini tanıt","Benim adım Ece.","My name is Ece.","Tanıştığıma memnun oldum.","Nice to meet you.","Nerelisin?","Where are you from?"},
        {"Sayılar ve renkler","Bir, iki, üç","One, two, three","Mavi bir çanta","A blue bag","Kırmızı","Red"},
        {"Günlük rutin","Her gün su içerim.","I drink water every day.","Okula giderim.","I go to school.","Saat kaç?","What time is it?"},
        {"Yemek ve içecek","Bir kahve istiyorum.","I would like a coffee.","Acıktım.","I am hungry.","Hesabı alabilir miyim?","Can I have the bill?"},
        {"Yol tarifi","Tuvalet nerede?","Where is the restroom?","Sola dön.","Turn left.","Düz devam et.","Go straight"},
        {"Geçmiş zaman","Dün film izledim.","I watched a movie yesterday.","Seni aradım.","I called you.","Geçen hafta","Last week"},
        {"Gelecek planları","Yarın çalışacağım.","I will study tomorrow.","Hafta sonu buluşalım.","Let's meet at the weekend.","Planın ne?","What is your plan?"},
        {"Fikir belirtme","Bence bu iyi bir fikir.","I think this is a good idea.","Katılıyorum.","I agree.","Emin değilim.","I am not sure."}
    };
    private static final String[] LEVELS={"BAŞLANGIÇ","TEMEL","ORTA"};
    private static final String[] LEVEL_INFO={"İlk kelimeler ve basit cümleler","Günlük hayatta kendini anlat","Daha akıcı konuşmaya başla"};

    private class CourseView extends View {
        Paint p=new Paint(3); float d,w,h,scroll=0,downY; int lesson=-1,q=0,selected=-1,correct=0; boolean finished=false;
        int bg=Color.rgb(246,248,244), ink=Color.rgb(31,45,40), muted=Color.rgb(112,129,119), green=Color.rgb(39,126,91), card=Color.WHITE;
        CourseView(){super(MainActivity.this);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        void box(Canvas c,float l,float t,float r,float b,float rad,int color){p.setColor(color);p.setStyle(Paint.Style.FILL);p.clearShadowLayer();c.drawRoundRect(new RectF(l,t,r,b),rad,rad,p);}
        void text(Canvas c,String s,float x,float y,float size,int color,boolean bold){p.setColor(color);p.setTextSize(size);p.setTextAlign(Paint.Align.LEFT);p.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));p.clearShadowLayer();c.drawText(s,x,y,p);}
        void center(Canvas c,String s,float x,float y,float size,int color,boolean bold){p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));p.setTextAlign(Paint.Align.CENTER);p.setColor(color);c.drawText(s,x,y,p);p.setTextAlign(Paint.Align.LEFT);}
        @Override protected void onDraw(Canvas raw){super.onDraw(raw);d=getResources().getDisplayMetrics().density;w=getWidth()/d;h=getHeight()/d;Canvas c=raw;c.save();c.scale(d,d);c.drawColor(bg);if(lesson<0)home(c);else practice(c);c.restore();}
        int doneCount(){int n=0;for(int i=0;i<LESSONS.length;i++)if(prefs.getBoolean("done"+i,false))n++;return n;}
        void home(Canvas c){
            text(c,"LINGO",22,38,13,green,true); center(c,"İngilizceye bugün başla",w/2,87,25,ink,true);
            center(c,"Sıfırdan adım adım. Her gün biraz daha ileri.",w/2,113,12,muted,false);
            box(c,18,135,w-18,226,20,green);text(c,"ÖĞRENME YOLUN",34,163,11,0xffd6f2df,true);
            text(c,doneCount()+" / "+LESSONS.length+" ders tamamlandı",34,191,17,Color.WHITE,true);
            box(c,34,202,w-34,209,5,0x5585d6ad);box(c,34,202,34+(w-68)*doneCount()/LESSONS.length,209,5,0xffd6f2df);
            float y=249-scroll;
            for(int level=0;level<3;level++){
                text(c,LEVELS[level],22,y+10,11,green,true);text(c,LEVEL_INFO[level],22,y+30,12,muted,false);y+=43;
                for(int j=level*3;j<level*3+3;j++){
                    box(c,18,y,w-18,y+66,16,card);box(c,29,y+13,68,y+53,12,0xffedf5ee);
                    center(c,prefs.getBoolean("done"+j,false)?"✓":String.format("%02d",j+1),48.5f,y+39,13,green,true);
                    text(c,LESSONS[j][0],82,y+28,14,ink,true);text(c,prefs.getBoolean("done"+j,false)?"Tamamlandı · tekrar et":"5 dakikalık ders",82,y+49,11,muted,false);
                    center(c,"›",w-38,y+41,23,muted,true);y+=76;
                } y+=10;
            }
        }
        void practice(Canvas c){
            box(c,18,20,83,56,13,card);center(c,"← GERİ",50,43,10,ink,true);
            if(finished){
                center(c,"DERS TAMAMLANDI!",w/2,h*.33f,22,green,true);center(c,correct+" / 3 doğru",w/2,h*.40f,17,ink,true);
                box(c,24,h*.48f,w-24,h*.59f,16,card);center(c,"Harika iş! Küçük adımlar büyük",w/2,h*.525f,13,ink,false);center(c,"ilerleme sağlar.",w/2,h*.55f,13,ink,false);
                box(c,24,h*.66f,w-24,h*.73f,15,green);center(c,"DERSLERE DÖN",w/2,h*.705f,13,Color.WHITE,true);return;
            }
            text(c,"DERS  "+(lesson+1),22,91,11,green,true);text(c,LESSONS[lesson][0],22,123,23,ink,true);
            box(c,22,143,w-22,149,4,0xffdfe7df);box(c,22,143,22+(w-44)*(q/3f),149,4,green);
            text(c,"DOĞRU CEVABI SEÇ",22,187,11,muted,true);
            center(c,LESSONS[lesson][q*2],w/2,252,19,ink,true);
            center(c,"Bu cümlenin İngilizcesi hangisi?",w/2,280,12,muted,false);
            String answer=LESSONS[lesson][q*2+1];String[] options=options(answer,q,lesson);
            for(int i=0;i<3;i++){
                float top=320+i*76;int color=selected==i?(options[i].equals(answer)?0xffe4f4e9:0xffffe9e6):card;
                box(c,20,top,w-20,top+60,15,color);text(c,String.valueOf((char)('A'+i)),36,top+36,12,green,true);text(c,options[i],64,top+36,14,ink,selected==i);
                if(selected==i)center(c,options[i].equals(answer)?"✓":"×",w-43,top+37,16,options[i].equals(answer)?green:0xffc35448,true);
            }
            if(selected>=0){String a=options[selected].equals(answer)?"Doğru! Çok iyi.":"Doğru cevap: "+answer;center(c,a,w/2,h-116,13,options[selected].equals(answer)?green:0xffb14c42,true);box(c,22,h-91,w-22,h-32,16,green);center(c,q==2?"DERSİ TAMAMLA":"DEVAM ET",w/2,h-56,14,Color.WHITE,true);}
        }
        String[] options(String answer,int question,int l){String a=LESSONS[(l+1)%9][question*2+1],b=LESSONS[(l+3)%9][question*2+1];int place=(l+question)%3;String[] out=new String[3];out[place]=answer;out[(place+1)%3]=a;out[(place+2)%3]=b;return out;}
        @Override public boolean onTouchEvent(MotionEvent e){float x=e.getX()/d,y=e.getY()/d;
            if(e.getAction()==MotionEvent.ACTION_DOWN){downY=y;return true;}
            if(e.getAction()==MotionEvent.ACTION_UP){if(lesson<0){if(Math.abs(y-downY)>24){scroll=Math.max(0,Math.min(660,scroll+downY-y));invalidate();return true;}float top=249-scroll;for(int i=0;i<9;i++){float t=top+43+(i/3)*281+(i%3)*76;if(y>=t&&y<=t+66){lesson=i;q=0;selected=-1;correct=0;finished=false;invalidate();return true;}}}
                else {if(y<65&&x<100){lesson=-1;invalidate();return true;}if(finished){if(y>h*.62f){lesson=-1;invalidate();return true;}}else if(selected<0){if(y>=320&&y<548){int choice=(int)((y-320)/76);if(choice>=0&&choice<3){selected=choice;if(options(LESSONS[lesson][q*2+1],q,lesson)[choice].equals(LESSONS[lesson][q*2+1]))correct++;invalidate();}}}else if(y>h-105){if(q<2){q++;selected=-1;}else{finished=true;prefs.edit().putBoolean("done"+lesson,true).apply();}invalidate();return true;}}
                return true;}return true;}
    }
}
