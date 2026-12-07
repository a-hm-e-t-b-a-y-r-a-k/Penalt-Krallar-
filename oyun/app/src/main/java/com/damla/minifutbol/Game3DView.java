package com.damla.minifutbol;

import android.content.Context;
import android.graphics.Color;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.Handler;
import android.os.Looper;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class Game3DView extends GLSurfaceView {
    public static final class Team {
        public final String name, shortName;
        public final int primary, secondary;
        public final String[] forwards, keepers;
        public final int[] forwardSkin, keeperSkin;
        Team(String n,String s,int a,int b,String[] f,String[] k,int[] fs,int[] ks){name=n;shortName=s;primary=a;secondary=b;forwards=f;keepers=k;forwardSkin=fs;keeperSkin=ks;}
    }
    private static final int SKIN_LIGHT=0xffd5a783,SKIN_MEDIUM=0xffa87555,SKIN_DARK=0xff70452f,SKIN_EAST_ASIAN=0xffdfb996;
    public static final Team[] TEAMS={
        new Team("GALATASARAY","GS",0xffae1443,0xfffab722,new String[]{"Victor Osimhen","Rafael Leao"},new String[]{"U\u011Furcan \u00C7ak\u0131r","G\u00FCnay G\u00FCven\u00E7"},new int[]{SKIN_DARK,SKIN_DARK},new int[]{SKIN_LIGHT,SKIN_LIGHT}),
        new Team("FENERBAH\u00C7E","FB",0xffffda24,0xff1350a0,new String[]{"Vedat Muriqi","Romelu Lukaku"},new String[]{"Ederson","Tar\u0131k \u00C7etin"},new int[]{SKIN_LIGHT,SKIN_DARK},new int[]{SKIN_MEDIUM,SKIN_LIGHT}),
        new Team("BE\u015E\u0130KTA\u015E","BJK",0xfff5f5f5,0xff171c25,new String[]{"Orkun K\u00F6k\u00E7\u00FC","Hyeongyu Oh"},new String[]{"Alexander N\u00FCbel","Do\u011Fan Alemdar"},new int[]{SKIN_LIGHT,SKIN_EAST_ASIAN},new int[]{SKIN_LIGHT,SKIN_LIGHT}),
        new Team("TRABZONSPOR","TS",0xff761734,0xff2a97cf,new String[]{"Paul Onuachu","Mohamed Salah"},new String[]{"Andr\u00E9 Onana","Ahmet Do\u011Fan Y\u0131ld\u0131r\u0131m"},new int[]{SKIN_DARK,SKIN_MEDIUM},new int[]{SKIN_DARK,SKIN_LIGHT})
    };

    public static final class State {
        public static final int MODE_DUEL=0,MODE_TRAINING=1,MODE_TOURNAMENT=2;
        public volatile boolean menu=true,playing=false,shooting=false,waiting=false,gameOver=false,playerTurn=true,suddenDeath=false;
        public volatile int mode=MODE_DUEL,selected=0,opponent=1,striker=0,keeper=0,opponentKeeper=0,difficulty=1,goals=0,aiGoals=0,taken=0,aiTaken=0,tournamentRound=0,bestGoals=0,wins=0,winStreak=0,cups=0;
        public volatile long gameId=0;
        public volatile boolean tournamentChampion=false;
        public volatile float ballX=0,ballY=.22f,ballZ=5.0f,targetX=0,targetY=1.0f,progress=0,power=1,keeperX=0,keeperTarget=0,keeperDive=0;
        public volatile String reaction="";
        public volatile long reactionUntil=0;
        public volatile boolean musicOn=true;
        public volatile boolean useRealModels=false;

        public void start(int team){selected=team;tournamentRound=0;tournamentChampion=false;opponent=(team+1)%TEAMS.length;striker=keeper=opponentKeeper=0;menu=false;playing=true;playerTurn=true;resetMatch();gameId++;}
        public void resetMatch(){goals=aiGoals=taken=aiTaken=0;ballX=0;ballY=.22f;ballZ=5.0f;keeperX=keeperTarget=keeperDive=0;shooting=waiting=gameOver=suddenDeath=false;reaction="";reactionUntil=0;playerTurn=true;}
        public void shoot(float x,float y,float p){if(shooting||waiting||gameOver)return;targetX=Math.max(-2.7f,Math.min(2.7f,x));targetY=Math.max(.25f,Math.min(2.05f,y));power=Math.max(.72f,Math.min(1.38f,p));progress=0;ballX=0;ballY=.22f;ballZ=5.0f;float error=difficulty==0?1.55f:(difficulty==1?.90f:.48f);float offset=((float)Math.random()*2f-1f)*error;keeperTarget=Math.max(-1.85f,Math.min(1.85f,targetX+offset));keeperDive=Math.signum(keeperTarget);shooting=true;reaction="";}
        public void shootByAI(){playerTurn=false;waiting=false;shooting=true;progress=0;ballX=0;ballY=.22f;ballZ=5.0f;keeperX=0;float range=difficulty==0?1.15f:(difficulty==1?2.0f:2.55f);targetX=(float)(Math.random()*range*2-range);targetY=.45f+(float)Math.random()*1.4f;power=.9f+(float)Math.random()*.25f;keeperTarget=0;keeperDive=0;reaction="";}
        public void diveTo(float x){keeperTarget=Math.max(-1.85f,Math.min(1.85f,x));keeperDive=Math.signum(keeperTarget-keeperX);}
        public void nextTournamentRound(){if(mode!=MODE_TOURNAMENT||!gameOver||goals<=aiGoals||tournamentRound!=0)return;tournamentRound=1;opponent=(selected+2)%TEAMS.length;resetMatch();gameId++;}
        public void returnToMenu(){menu=true;playing=false;gameOver=false;shooting=waiting=false;}
    }

    private final Renderer renderer;
    private final Handler frameHandler=new Handler(Looper.getMainLooper());
    private final Runnable frameTick=new Runnable(){@Override public void run(){requestRender();frameHandler.postDelayed(this,renderer.state.playing?33:100);}};
    public Game3DView(Context context,State state){super(context);setEGLContextClientVersion(2);renderer=new Renderer(state);setRenderer(renderer);setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);}
    @Override public void onResume(){super.onResume();frameHandler.removeCallbacks(frameTick);frameHandler.post(frameTick);}
    @Override public void onPause(){frameHandler.removeCallbacks(frameTick);super.onPause();}

    private static final class Renderer implements GLSurfaceView.Renderer {
        private final State state;
        private int program,aPosition,uMvp,uColor;
        private Mesh cube,sphere;
        private final float[] projection=new float[16],view=new float[16],model=new float[16],temp=new float[16],mvp=new float[16];
        private final Handler gameHandler=new Handler(Looper.getMainLooper());
        private float frame=0;
        private boolean facingGoal=false;
        private float facingPivotX,facingPivotZ;
        Renderer(State s){state=s;}
        @Override public void onSurfaceCreated(GL10 gl,EGLConfig config){
            GLES20.glClearColor(.025f,.045f,.075f,1);GLES20.glEnable(GLES20.GL_DEPTH_TEST);GLES20.glDisable(GLES20.GL_CULL_FACE);GLES20.glEnable(GLES20.GL_BLEND);GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA);
            String vs="attribute vec3 aPosition; uniform mat4 uMvp; uniform vec4 uColor; varying vec4 vColor; void main(){gl_Position=uMvp*vec4(aPosition,1.0); vec3 n=normalize(aPosition); vec3 light=normalize(vec3(-0.42,0.78,0.48)); float diffuse=max(dot(n,light),0.0); float rim=pow(1.0-max(dot(n,vec3(0.0,0.0,1.0)),0.0),2.0)*0.08; float l=0.40+0.52*diffuse+rim+0.05*max(0.0,aPosition.y); vColor=vec4(uColor.rgb*l,uColor.a);} ";
            String fs="precision mediump float; varying vec4 vColor; void main(){gl_FragColor=vColor;}";
            program=link(vs,fs);aPosition=GLES20.glGetAttribLocation(program,"aPosition");uMvp=GLES20.glGetUniformLocation(program,"uMvp");uColor=GLES20.glGetUniformLocation(program,"uColor");cube=new Mesh(cubeVertices());sphere=new Mesh(sphereVertices(14,20));
        }
        @Override public void onSurfaceChanged(GL10 gl,int width,int height){GLES20.glViewport(0,0,width,height);float aspect=width/(float)Math.max(1,height);Matrix.perspectiveM(projection,0,53,aspect,.1f,80f);}
        @Override public void onDrawFrame(GL10 gl){
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);frame+=.06f;Matrix.setLookAtM(view,0,0,5.5f,13.4f,0,1.0f,0,0,1,0);
            drawScene();if(state.shooting)updateShot();
        }
        private void drawScene(){
            boolean homeAttacks=state.playerTurn||state.mode==State.MODE_TRAINING;
            Team attack=TEAMS[homeAttacks?state.selected:state.opponent],defend=TEAMS[homeAttacks?state.opponent:state.selected];
            // Stadium bowl and field, with painted mowing lanes and penalty markings.
            box(0,-.28f,2.0f,14,.5f,25,0xff102a23);
            box(0,-.015f,2,12,.08f,21,0xff167443);
            for(int i=0;i<8;i++)box(-5.25f+i*1.5f,.028f,2,1.45f,.015f,20,(i%2==0)?0xff197d4b:0xff177646);
            box(-6.35f,.34f,2,.16f,.62f,18,0xff203752);box(6.35f,.34f,2,.16f,.62f,18,0xff203752);
            for(int i=0;i<5;i++){int ad=(i%2==0)?0xffe2c247:0xff58a9ce;box(-6.25f,.35f,-5.8f+i*3.4f,.04f,.22f,.85f,ad);box(6.25f,.35f,-5.8f+i*3.4f,.04f,.22f,.85f,ad);}
            int line=0xffe5f2e7;box(0,.045f,2,11.9f,.025f,.055f,line);box(0,.045f,12.0f,11.9f,.025f,.055f,line);box(-5.95f,.045f,2,.055f,.025f,20,line);box(5.95f,.045f,2,.055f,.025f,20,line);
            box(0,.05f,-.95f,7.0f,.025f,.055f,line);box(-3.5f,.05f,-2.0f,.055f,.025f,2.1f,line);box(3.5f,.05f,-2.0f,.055f,.025f,2.1f,line);box(0,.05f,-3.05f,7.0f,.025f,.055f,line);box(0,.052f,-1.0f,4.1f,.025f,.055f,line);box(-2.05f,.052f,-2.0f,.05f,.025f,2.1f,line);box(2.05f,.052f,-2.0f,.05f,.025f,2.1f,line);
            sphere(0,.065f,-1.0f,.08f,.025f,.08f,0xfff7f7ec);
            drawStands();drawGoal();
            if(state.reaction.startsWith("GOOOL")&&state.reactionUntil>System.currentTimeMillis())drawCelebration();
            if(state.shooting&&state.progress>.22f){float keeperSpeed=homeAttacks?(state.difficulty==0?.10f:(state.difficulty==1?.13f:.16f)):.14f;state.keeperX+=clamp(state.keeperTarget-state.keeperX,-keeperSpeed,keeperSpeed);}
            float keeperPose=state.shooting?clamp((state.progress-.18f)/.34f,0,1):(state.waiting?1:0);
            sphere(state.keeperX,.055f,-2.55f,.63f,.035f,.40f,0xff0e3929);
            int keeperIndex=homeAttacks?state.opponentKeeper:state.keeper,forwardIndex=homeAttacks?state.striker:0;
            drawPerson(state.keeperX,-.18f*keeperPose,-2.55f,defend.primary,defend.secondary,true,keeperIndex,defend.keeperSkin[keeperIndex]);
            float shotPhase=state.shooting||state.waiting?state.progress:0;
            float runUp=Math.min(1,shotPhase/.22f);runUp=runUp*runUp*(3-2*runUp);
            drawPerson(0,.0f,5.85f-.78f*runUp,attack.primary,attack.secondary,false,forwardIndex,attack.forwardSkin[forwardIndex]);
            float bx=state.shooting?state.ballX:0,by=state.shooting?state.ballY:.24f,bz=state.shooting?state.ballZ:5.05f;
            sphere(bx,.055f,bz,.34f,.035f,.29f,0xff0e3929);drawBall(bx,by,bz);
        }
        private void drawStands(){
            // Night arena: layered seating, pitch-side boards and a roof ring.
            box(0,2.7f,-6.25f,15.6f,5.0f,1.15f,0xff101a2a);
            box(-7.25f,2.2f,1.7f,1.0f,4.3f,19.0f,0xff142438);
            box(7.25f,2.2f,1.7f,1.0f,4.3f,19.0f,0xff142438);
            for(int row=0;row<5;row++){
                float y=1.10f+row*.43f,z=-5.10f+row*.30f;
                int fascia=(row%2==0)?0xff34445a:0xff26364b;
                box(0,y,z,14.2f,.11f,.25f,fascia);
                box(-7.08f,y,1.5f,.16f,.11f,18.0f,fascia);
                box(7.08f,y,1.5f,.16f,.11f,18.0f,fascia);
            }
            boolean cheering=state.reaction.startsWith("GOOOL")&&state.reactionUntil>System.currentTimeMillis();
            float cheer=cheering?.075f:.018f;
            int homeColor=TEAMS[state.selected].primary,awayColor=TEAMS[state.opponent].primary;
            for(int row=0;row<3;row++)for(int col=0;col<13;col++){
                float x=-6.2f+col*1.03f;
                float bounce=(float)Math.sin(frame*2.2f+col*1.7f+row)*cheer;
                float y=1.42f+row*.53f+bounce,z=-4.72f+row*.28f;
                int shirt=(col%4==0)?homeColor:((col%4==1)?awayColor:(((col+row)%2==0)?0xffe8e7df:0xff3976a0));
                sphere(x,y+.105f,z,.075f,.085f,.07f,(col%5==0)?0xffb87855:0xffd4ad88);
                sphere(x,y-.025f,z,.105f,.115f,.08f,shirt);
            }
            for(int i=0;i<8;i++){
                float x=-6.1f+i*1.75f;
                int banner=(i%2==0)?homeColor:awayColor;
                box(x,.58f,-4.18f,1.55f,.32f,.08f,banner);
                box(x,.58f,-4.12f,1.22f,.035f,.025f,0xfff5f1df);
            }
            // Floodlights above the roofline frame the penalty area.
            for(int side=-1;side<=1;side+=2){
                float lx=side*6.45f;
                box(lx,4.9f,-3.65f,.10f,2.2f,.10f,0xff8291a5);
                box(lx,6.05f,-3.65f,.82f,.18f,.30f,0xffe9f3ff);
                sphere(lx,6.08f,-3.43f,.38f,.10f,.10f,0xfffff0c5);
            }
        }
        private void drawGoal(){
            int white=0xfff4f4ed;box(-2.2f,1.05f,-3.35f,.13f,2.1f,.16f,white);box(2.2f,1.05f,-3.35f,.13f,2.1f,.16f,white);box(0,2.1f,-3.35f,4.5f,.13f,.16f,white);
            int net=0x99e6eef2;
            long now=System.currentTimeMillis();boolean ripple=state.reaction.startsWith("GOOOL")&&state.reactionUntil>now;
            float elapsed=ripple?2200-(state.reactionUntil-now):0;
            float netFlex=ripple?1.15f*(float)Math.exp(-elapsed/1000.0)*(0.72f+0.28f*(float)Math.cos(elapsed*.035f)):0;
            // Segment the back net so the impact point can push it inward and send a ripple outward.
            for(int gx=0;gx<=6;gx++){
                float nx=-2f+gx*(4f/6f);
                for(int row=0;row<4;row++){
                    float ny=.20f+row*.52f+.26f;
                    float bend=netBend(nx,ny,netFlex),sway=netSway(nx,ny,elapsed,ripple);
                    box(nx+sway,ny,-3.25f-bend,.018f,.52f,.018f,net);
                }
            }
            for(int row=0;row<4;row++){
                float ny=.20f+row*.52f;
                for(int segment=0;segment<6;segment++){
                    float nx=-1.67f+segment*.67f;
                    float bend=netBend(nx,ny,netFlex),sway=netSway(nx,ny,elapsed,ripple);
                    box(nx+sway,ny,-3.25f-bend,.67f,.018f,.018f,net);
                }
            }
            // Side net and floor remain taut while the rear mesh flexes.
            for(int x=-4;x<=4;x++){float nx=x*.5f;box(nx,.08f,-2.72f,.018f,.018f,1.08f,net);}
            for(int y=0;y<6;y++){float ny=.15f+y*.34f;box(0,ny,-2.72f,4.25f,.018f,.018f,net);}
            box(-2.12f,1.02f,-2.72f,.018f,1.95f,1.08f,net);box(2.12f,1.02f,-2.72f,.018f,1.95f,1.08f,net);
        }
        private float netBend(float x,float y,float amount){
            float dx=x-state.targetX,dy=y-state.targetY;
            return amount*(float)Math.exp(-(dx*dx*.55f+dy*dy*.65f));
        }
        private float netSway(float x,float y,float elapsed,boolean active){
            if(!active)return 0;
            float dx=x-state.targetX,dy=y-state.targetY,distance=(float)Math.sqrt(dx*dx+dy*dy);
            return .18f*(float)Math.sin(elapsed*.04f-distance*2.4f)*(float)Math.exp(-elapsed/900.0)*(float)Math.exp(-distance*.35f);
        }
        private void drawPerson(float x,float y,float z,int shirt,int shorts,boolean keeper,int style,int skinTone){
            if(state.useRealModels&&state.playing)return;
            // Rounded, articulated footballer with a short run-up and a readable kick pose.
            facingGoal=!keeper;facingPivotX=x;facingPivotZ=z;
            float approach=!keeper&&state.shooting?clamp(state.progress/.22f,0,1):0;
            float runPulse=approach>0&&approach<1?(float)Math.sin(approach*Math.PI):0;
            float bob=keeper?0:(float)Math.sin(frame*3)*.018f+runPulse*.035f;
            float dive=keeper?state.keeperDive*clamp((state.progress-.18f)/.34f,0,1):0;
            float kick=(!keeper&&state.shooting)?(float)Math.sin(clamp((state.progress-.10f)/.24f,0,1)*(float)Math.PI):0;
            float torsoLean=keeper?0:-runPulse*7-kick*7;
            float stride=runPulse*24;
            float lateral=keeper?dive*.24f:0;
            float px=x+lateral;
            int skin=skinTone;
            int hair=(style%2==0)?0xff292321:0xff493027;
            int glove=0xffffd34f;
            int jersey=keeper?0xfff2a623:shirt;
            int shortsColor=keeper?0xff182b43:shorts;

            sphere(x,y+.09f+bob,z+.02f,.40f,.055f,.30f,0x55302d2a);
            // Natural silhouette: shoulders taper into the waist, with a separate collar and kit trim.
            sphereRot(px,y+1.00f+bob,z,.285f,.39f,.19f,jersey,torsoLean+dive*12);
            sphere(px,y+.68f+bob,z+.015f,.255f,.17f,.18f,shortsColor);
            sphere(px,y+1.37f+bob,z,.085f,.12f,.085f,skin);
            sphereRot(px,y+1.275f+bob,z+.025f,.105f,.035f,.11f,shortsColor,torsoLean);
            sphere(px-.19f,y+1.15f+bob,z+.166f,.045f,.065f,.018f,shortsColor);
            sphere(px-.19f,y+1.27f+bob,z+.168f,.034f,.043f,.018f,0xffffd34f);
            sphere(px+.13f,y+1.05f+bob,z+.167f,.018f,.22f,.018f,0x99ffffff);
            sphere(px-.16f,y+1.29f+bob,z+.12f,.055f,.035f,.035f,shorts);
            sphere(px+.16f,y+1.29f+bob,z+.12f,.055f,.035f,.035f,shorts);
            // Fine team-color piping and a collar make the kit read as fabric, not armor.
            sphere(px,y+1.04f+bob,z-.185f,.014f,.24f,.012f,shorts);
            sphere(px,y+1.04f+bob,z+.185f,.014f,.24f,.012f,shorts);

            // Head, ears, fringe, eyes and mouth use small rounded forms instead of flat marks.
            float headBob=bob+torsoLean*.001f;
            sphere(px,y+1.55f+headBob,z,.19f,.225f,.19f,skin);
            sphere(px,y+1.70f+headBob,z-.015f,.197f,.105f,.195f,hair);
            sphere(px,y+1.66f+headBob,z+.145f,.14f,.055f,.05f,hair);
            sphere(px-.195f,y+1.55f+headBob,z,.035f,.06f,.045f,skin);
            sphere(px+.195f,y+1.55f+headBob,z,.035f,.06f,.045f,skin);
            sphere(px-.07f,y+1.57f+headBob,z+.178f,.018f,.022f,.012f,0xff282320);
            sphere(px+.07f,y+1.57f+headBob,z+.178f,.018f,.022f,.012f,0xff282320);
            sphereRot(px-.07f,y+1.61f+headBob,z+.183f,.045f,.012f,.012f,hair,-7);
            sphereRot(px+.07f,y+1.61f+headBob,z+.183f,.045f,.012f,.012f,hair,7);
            sphere(px,y+1.52f+headBob,z+.197f,.022f,.034f,.022f,skin);
            sphere(px,y+1.45f+headBob,z+.19f,.032f,.01f,.012f,0xff74483c);

            // Arms counter-swing during the approach, then open naturally for the strike or dive.
            float armSwing=keeper?0:(float)Math.sin(frame*3)*3+stride*.65f;
            float leftDive=-dive*38,rightDive=-dive*38;
            sphereRot(px-.32f,y+1.13f+bob,z,.125f,.245f,.13f,jersey,-12+leftDive-armSwing);
            sphereRot(px+.32f,y+1.13f+bob,z,.125f,.245f,.13f,jersey,12+rightDive+armSwing-kick*8);
            sphere(px-.43f,y+.91f+bob,z+.015f,.082f,.085f,.082f,skin);
            sphere(px+.43f,y+.91f+bob,z+.015f,.082f,.085f,.082f,skin);
            sphereRot(px-.42f-dive*.12f,y+.83f+bob,z+.015f,.078f,.19f,.08f,skin,-8-dive*54-armSwing*.65f);
            sphereRot(px+.42f-dive*.12f,y+.83f+bob,z+.015f,.078f,.19f,.08f,skin,8-dive*54+armSwing*.65f-kick*12);
            sphere(px-.47f-dive*.20f,y+.66f+bob,z+.045f,.095f,.10f,.10f,keeper?glove:skin);
            sphere(px+.47f-dive*.20f,y+.66f+bob,z+.045f,.095f,.10f,.10f,keeper?glove:skin);
            if(keeper){sphere(px-.47f-dive*.20f,y+.66f+bob,z+.14f,.065f,.02f,.012f,0xfff6f2e8);sphere(px+.47f-dive*.20f,y+.66f+bob,z+.14f,.065f,.02f,.012f,0xfff6f2e8);}

            // Knees, socks and cleats: the plant leg stays firm while the striking leg follows through.
            float plantAngle=keeper?dive*13:-stride*.55f;
            float strikeAngle=keeper?dive*13:stride*.55f-kick*48;
            sphereRot(px-.14f,y+.42f+bob,z,.105f,.235f,.115f,shortsColor,plantAngle);
            sphereRot(px+.14f,y+.42f+bob,z,.105f,.235f,.115f,shortsColor,strikeAngle);
            sphere(px-.14f,y+.255f+bob,z+.018f,.081f,.082f,.09f,skin);
            sphere(px+.14f,y+.255f+bob,z+.018f,.081f,.082f,.09f,skin);
            sphereRot(px-.14f,y+.24f+bob,z+.005f,.078f,.19f,.085f,0xff202632,plantAngle*.45f);
            sphereRot(px+.14f,y+.24f+bob,z+.005f,.078f,.19f,.085f,0xff202632,strikeAngle*.55f);
            sphereRot(px-.14f,y+.30f+bob,z+.07f,.08f,.15f,.07f,0xfff2f0e7,plantAngle*.45f);
            sphereRot(px+.14f,y+.30f+bob,z+.07f,.08f,.15f,.07f,0xfff2f0e7,strikeAngle*.55f);
            sphereRot(px-.14f,y+.075f+bob,z+.12f,.14f,.065f,.19f,0xff111720,plantAngle*.45f);
            sphereRot(px+.14f,y+.075f+bob,z+.12f,.14f,.065f,.19f,0xff111720,strikeAngle*.55f);
            sphere(px-.14f,y+.07f+bob,z+.27f,.07f,.016f,.018f,0xffffd34f);
            sphereRot(px+.14f,y+.07f+bob,z+.27f,.07f,.016f,.018f,0xffffd34f,strikeAngle*.55f);
            facingGoal=false;
        }
        private void drawBall(float x,float y,float z){sphere(x,y,z,.24f,.24f,.24f,0xfff8f8f2);float a=frame*3.2f;for(int i=0;i<5;i++){float angle=a+i*1.256f;sphere(x+(float)Math.cos(angle)*.13f,y+(float)Math.sin(angle)*.13f,z+(float)Math.sin(angle*1.7f)*.13f,.055f,.055f,.055f,0xff252a32);}}
        private void updateShot(){
            state.progress+=.04f*state.power;float t=Math.min(1,state.progress);float flight=clamp((t-.22f)/.78f,0,1);state.ballX=state.targetX*flight;state.ballZ=5.0f-8.7f*flight;state.ballY=.22f+(state.targetY-.22f)*flight+1.0f*(float)Math.sin(flight*Math.PI)*state.power;
            if(t>=1){float saveRadius=state.difficulty==0?.56f:(state.difficulty==1?.74f:.86f);boolean saved=Math.abs(state.targetX-state.keeperX)<saveRadius&&state.targetY<2.0f;boolean goal=!saved&&Math.abs(state.targetX)<2.1f&&state.targetY<2.05f;
                if(state.playerTurn){state.taken++;if(goal)state.goals++;}else{state.aiTaken++;if(goal)state.aiGoals++;}
                state.reaction=goal?"GOOOL! TRIBUNLER COSUYOR!":(saved?"KURTARDI! TARAFTARLAR ISLIKLIYOR!":"DISARI! TRIBUNLER UZULDU...");state.reactionUntil=System.currentTimeMillis()+2200;state.shooting=false;state.waiting=true;
                if(state.mode==State.MODE_TRAINING){if(state.taken>=5)gameHandler.postDelayed(()->state.gameOver=true,1000);else gameHandler.postDelayed(this::prepareNextShot,1200);}
                else if(state.playerTurn)gameHandler.postDelayed(state::shootByAI,1150);
                else if(state.aiTaken>=5){
                    if(state.goals!=state.aiGoals)gameHandler.postDelayed(()->state.gameOver=true,1000);
                    else gameHandler.postDelayed(()->{state.suddenDeath=true;prepareNextShot();state.playerTurn=true;},1200);
                }
                else gameHandler.postDelayed(()->{prepareNextShot();state.playerTurn=true;},1200);
            }
        }
        private void prepareNextShot(){state.ballX=0;state.ballY=.22f;state.ballZ=5.0f;state.keeperX=state.keeperTarget=state.keeperDive=0;state.waiting=false;}
        private void drawCelebration(){int[] colors={0xffffd447,0xfff6f7f2,0xff3dcf8e,0xff57a9ff};for(int i=0;i<10;i++){float t=(frame*.22f+i*.137f)%1f;float x=(float)Math.sin(frame*1.8f+i*2.4f)*(1.1f+t*1.2f);float y=2.8f-t*2.2f;float z=-1.65f+(float)Math.cos(i*3.1f)*.7f;sphere(x,y,z,.045f,.075f,.045f,colors[i%colors.length]);}}
        private float clamp(float v,float min,float max){return Math.max(min,Math.min(max,v));}
        private void box(float x,float y,float z,float sx,float sy,float sz,int color){draw(cube,x,y,z,sx,sy,sz,color);}
        private void boxRot(float x,float y,float z,float sx,float sy,float sz,int color,float angle){transformObject(x,y,z,sx,sy,sz,angle);drawModel(cube,color);}
        private void sphereRot(float x,float y,float z,float sx,float sy,float sz,int color,float angle){transformObject(x,y,z,sx,sy,sz,angle);drawModel(sphere,color);}
        private void sphere(float x,float y,float z,float sx,float sy,float sz,int color){draw(sphere,x,y,z,sx,sy,sz,color);}
        private void draw(Mesh mesh,float x,float y,float z,float sx,float sy,float sz,int color){transformObject(x,y,z,sx,sy,sz,0);drawModel(mesh,color);}
        private void transformObject(float x,float y,float z,float sx,float sy,float sz,float angle){Matrix.setIdentityM(model,0);if(facingGoal){Matrix.translateM(model,0,2*facingPivotX-x,y,2*facingPivotZ-z);Matrix.rotateM(model,0,180,0,1,0);}else Matrix.translateM(model,0,x,y,z);Matrix.rotateM(model,0,angle,0,0,1);Matrix.scaleM(model,0,sx,sy,sz);}
        private void drawModel(Mesh mesh,int color){
            Matrix.multiplyMM(temp,0,view,0,model,0);Matrix.multiplyMM(mvp,0,projection,0,temp,0);
            GLES20.glUseProgram(program);GLES20.glUniformMatrix4fv(uMvp,1,false,mvp,0);GLES20.glUniform4f(uColor,Color.red(color)/255f,Color.green(color)/255f,Color.blue(color)/255f,Color.alpha(color)/255f);
            GLES20.glEnableVertexAttribArray(aPosition);mesh.vertices.position(0);GLES20.glVertexAttribPointer(aPosition,3,GLES20.GL_FLOAT,false,0,mesh.vertices);GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,mesh.count);GLES20.glDisableVertexAttribArray(aPosition);
        }
        private int link(String vs,String fs){int v=shader(GLES20.GL_VERTEX_SHADER,vs),f=shader(GLES20.GL_FRAGMENT_SHADER,fs),pr=GLES20.glCreateProgram();GLES20.glAttachShader(pr,v);GLES20.glAttachShader(pr,f);GLES20.glLinkProgram(pr);return pr;}
        private int shader(int type,String src){int sh=GLES20.glCreateShader(type);GLES20.glShaderSource(sh,src);GLES20.glCompileShader(sh);return sh;}
        private static final class Mesh{final FloatBuffer vertices;final int count;Mesh(float[] data){count=data.length/3;ByteBuffer b=ByteBuffer.allocateDirect(data.length*4).order(ByteOrder.nativeOrder());vertices=b.asFloatBuffer();vertices.put(data).position(0);}}
        private float[] cubeVertices(){return new float[]{-.5f,-.5f,.5f,.5f,-.5f,.5f,.5f,.5f,.5f,-.5f,-.5f,.5f,.5f,.5f,.5f,-.5f,.5f,.5f,-.5f,-.5f,-.5f,-.5f,.5f,-.5f,.5f,.5f,-.5f,-.5f,-.5f,-.5f,.5f,.5f,-.5f,.5f,.5f,-.5f,.5f,-.5f,.5f,.5f,-.5f,.5f,.5f,.5f,.5f,-.5f,.5f,-.5f,-.5f,-.5f,.5f,.5f,-.5f,.5f,-.5f,-.5f,.5f,.5f,.5f,.5f,.5f,-.5f,.5f,.5f,-.5f,-.5f,.5f,-.5f,.5f,.5f,-.5f,.5f,.5f,.5f,-.5f,-.5f,.5f,-.5f,-.5f,.5f,.5f,-.5f,-.5f,.5f,.5f,.5f,.5f,.5f,.5f,-.5f,.5f,-.5f,-.5f,-.5f,.5f,-.5f,-.5f,-.5f,.5f,.5f,-.5f,-.5f,.5f,.5f,.5f,.5f,.5f,-.5f};}
        private float[] sphereVertices(int lat,int lon){float[] data=new float[lat*lon*6*3];int at=0;for(int i=0;i<lat;i++){float a0=(float)Math.PI*i/lat,a1=(float)Math.PI*(i+1)/lat;for(int j=0;j<lon;j++){float b0=(float)(2*Math.PI*j/lon),b1=(float)(2*Math.PI*(j+1)/lon);float[] p00=point(a0,b0),p01=point(a0,b1),p10=point(a1,b0),p11=point(a1,b1);at=put(data,at,p00,p10,p11);at=put(data,at,p00,p11,p01);}}return data;}
        private float[] point(float a,float b){return new float[]{(float)(Math.sin(a)*Math.cos(b)),(float)Math.cos(a),(float)(Math.sin(a)*Math.sin(b))};}
        private int put(float[] d,int at,float[] a,float[] b,float[] c){for(float v:a)d[at++]=v;for(float v:b)d[at++]=v;for(float v:c)d[at++]=v;return at;}
    }
}
