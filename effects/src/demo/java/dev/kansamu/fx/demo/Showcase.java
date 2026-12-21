package dev.kansamu.fx.demo;

import dev.kansamu.fx.*;
import dev.kansamu.fx.gl.FxOffscreen;
import java.io.*;
import java.util.Arrays;
import static dev.kansamu.fx.FxPoint.*;
import static dev.kansamu.fx.FxFields.Material.*;
import static java.lang.Math.*;

/** Standalone animation and field renderer. No asset pack, game bootstrap or world tick. */
public final class Showcase {
    static final int W=1280,H=720, ICE=0x22d9ff, GOLD=0xffa638, LILAC=0xb18aff;
    static final FxGesture SWEEP=FxGesture.sweep(new FxPulse(0,17,27,35));
    static final FxGesture JET=FxGesture.impact(new FxPulse(0,18,32,48));
    static final FxEmitter SPRAY=new FxEmitter(88,14,5,
            new FxCurve(0,0,.1f,1,.55f,.8f,1,0),new FxCurve(0,.3f,.12f,1,1,0));
    static final FxBudget LIMIT=new FxBudget(1536);
    static final FxFields FX=new FxFields(LIMIT,1,FxFields.Style.valueOf(System.getProperty("fxStyle","FLOW")));
    static final FxPoint UP=new FxPoint(0,.88,-.48);
    static final double TAU2=2*PI;
    static double fade(double x) { return FxClip.ease((float)x); }
    static FxPoint dir(double angle) {return new FxPoint(sin(angle),0,cos(angle));}

    static void jet(FxPoint center,float t,int color) {
        var beat=JET.timing().at(t);
        if(beat==null)return;
        var pose=JET.at(t);
        double u=beat.smooth(), power=pose.light();
        double phase=pose.turn()*TAU2;
        if(t<18) {
            FX.band(DISC,center,X,Z,ZERO,0,1.95,0,TAU2,color,fade(t/5),u,t,0);
            for(int i=0;i<3;i++){
                double a=phase+i*TAU2/3;
                FX.ribbon(f->{
                    var r=dir(a+f*2.78);
                    return new FxFields.Slice(center.add(r.scale((1.58-.78*u)*(1-.26*f)))
                            .add(Y.scale(.08+f*.62*u)),Y.scale(.25*sin(f*PI)));
                },28,color,.78*fade(t/9),t,0);
            }
            FX.star(center.add(Y.scale(.15+u*.9)),X.scale(.65),UP.scale(.85),color,fade(t/14));
            return;
        }
        double h=fade((t-18)/3.8)*(1-fade((t-27)/11));
        if(h>.005) {
            FX.band(COLUMN,center,X,Z,Y.scale(h*3.95),.18,1.12,0,TAU2,color,.71*h,0,t,1-h);
            for(int i=0;i<4;i++){
                double a=phase+i*PI/2;
                FX.ribbon(f->{
                    var r=dir(a+f*2.72);
                    return new FxFields.Slice(center.add(r.scale(.16+.73*f*f)).add(Y.scale(h*3.26*f)),
                            r.scale(h*.37*sin(f*PI)));
                },24,color,.73*h,t,1-h);
            }
        }
        FX.star(center.add(Y.scale(.15)),X.scale(FX.pixel()?1.42:3.1),UP.scale(FX.pixel()?.62:1.24),color,power);
        FX.star(center.add(Y.scale(1.08)),X.scale(.57),UP.scale(FX.pixel()?1.82:3.81),color,power);
        double r=.33+1.69*fade((t-18)/9)+.92*fade((t-28)/19);
        FX.band(FOAM,center,X,Z,ZERO,r-.31,r+.31,0,TAU2,color,.89,0,t,fade((t-26)/21));
        SPRAY.sample(t-18,false,1,(i,b,f,seed,alpha,scale)->{
            var p=center.add(dir(i*2.39996).scale(.19+f*(1.15+1.65*seed)))
                    .add(Y.scale((.41+2.1*seed)*4*f*(1-f)));
            if(FX.pixel() && i%3!=0) {
                if(i%2==0) FX.shard(p,(.033+.042*seed)*scale,(.04+.105*seed)*scale,i+f*2,color,.98*alpha);
                return;
            }
            FX.star(p,X.scale(.13*scale),UP.scale((.13+.2*seed)*scale),color,.92*alpha);
        });
    }

    static void sweep(float t,int color) {
        var beat=SWEEP.timing().at(t);
        if(beat==null)return;
        var pose=SWEEP.at(t);
        double a=-1.57+PI*fade((t-17)/10), hot=pose.light();
        double wake=fade(t/4)*(1-fade((t-17)/4));
        var center=Z.scale(-1.26);
        FX.band(SECTOR,center,X,Z,ZERO,0,4.18,-1.59,3.18,color,wake*.8,fade(t/17),t,0);
        for(int k=0;k<3;k++){
            double offset=k*TAU2/3;
            FX.ribbon(f->{
                var ray=dir(offset+pose.turn()*TAU2-f*2.31);
                var p=center.add(ray.scale(.35+.76*f)).add(Y.scale(.18+f*(1.72-.52*pose.effort())));
                return new FxFields.Slice(p,ray.scale(.36*sin(PI*f)));
            },30,color,fade(t/5)*(1-fade((t-25)/10)),t,0);
        }
        var tip=center.add(dir(a).scale(4.1));
        FX.star(tip,X.scale(FX.pixel()?.65:.97),UP.scale(FX.pixel()?.92:1.49),color,hot);
        FX.ribbon(f -> {
            var ray=dir(a-.26*sin(PI*f));
            return new FxFields.Slice(center.add(ray.scale(.22+3.88*f))
                    .add(Y.scale((.74-.21*pose.effort())*sin(f*PI))),
                    Y.scale((.39+.47*hot)*sin(f*PI)));
        },44,color,hot,t,fade((t-27)/8));
        if(t<17)return;
        double len=min(a+1.57,2.92);
        FX.band(FxFields.Material.SWEEP,center,X,Z,ZERO,2.08,4.23,a-len,len,color,1,0,t,fade((t-26)/8));
        for(int i=0;i<3;i++){
            double lift=.44*i;
            FX.ribbon(f->{
                var ray=dir(a-len*(1-f));
                return new FxFields.Slice(center.add(ray.scale(4.12-lift)).add(Y.scale(.12+lift*(1-f))),
                        ray.scale(.19+.22*sin(PI*f)));
            },38,color,.88,t,fade((t-27)/8));
        }
        SPRAY.sample(t-17,false,1,(i,b,f,seed,alpha,size)->{
            var ray=dir(-1.57+PI*fade(b/5));
            var chip=center.add(ray.scale(3.76+f*1.08)).add(Y.scale(f*(1-f)*3*seed));
            if(FX.pixel() && i%3!=0) {
                FX.shard(chip,.05*size,(.04+.05*seed)*size,i+f*2,color,alpha);
                return;
            }
            FX.star(chip,
                    X.scale(.13*size),UP.scale(.18*size),color,alpha);
        });
    }

    public static void main(String[] args) throws Exception {
        var encoder=new ProcessBuilder(args[0],"-loglevel","error","-y","-f","rawvideo","-pix_fmt","bgr24",
                "-s",W+"x"+H,"-framerate","60","-i","pipe:0","-c:v","libx264","-crf","15",
                "-preset","fast","-pix_fmt","yuv420p","-movflags","+faststart",args[1])
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        var backdrop=new int[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            double dx=(x-W*.5)/W,dy=(y-H*.55)/H;
            double v=exp(-8*dx*dx-6*dy*dy);
            backdrop[x+y*W]=((int)(4+10*v)<<16)|((int)(10+32*v)<<8)|(int)(23+44*v);
        }
        var rgb=new int[W*H];
        var depth=new float[W*H];
        Arrays.fill(depth,-32);
        var bytes=new byte[W*H*3];
        try(var pipe=encoder.getOutputStream();var engine=new FxOffscreen(W,H)){
            for(int frame=0;frame<480;frame++){
                float t=frame/3f;
                LIMIT.reset(1);
                System.arraycopy(backdrop,0,rgb,0,rgb.length);
                if(t<40)sweep(t,GOLD);
                else if(t<93)jet(ZERO,t-40,ICE);
                else {
                    jet(new FxPoint(-2.5,0,-.95),t-93,ICE);
                    jet(new FxPoint(2.5,0,-.95),t-99,ICE);
                    jet(new FxPoint(0,0,1.64),t-107,LILAC);
                }
                double angle=.19*sin(.079*t), c=cos(angle), s=sin(angle);
                engine.record(FX,p->{
                    double x=p.x()*c+p.z()*s,z=p.z()*c-p.x()*s;
                    return new FxPoint(x*.164,.18+(.47*z-.88*p.y())*.292,p.y()*.47+z*.88);
                });
                engine.composite(rgb,depth);
                int n=0;
                for(int pixel:rgb){bytes[n++]=(byte)pixel;bytes[n++]=(byte)(pixel>>8);bytes[n++]=(byte)(pixel>>16);}
                pipe.write(bytes);
            }
            if(engine.shadedPixels()==0)throw new AssertionError("No emission");
        }
        if(encoder.waitFor()!=0)throw new IOException("Encoder failed");
        System.out.println("Standalone 480 frames, 60 fps");
    }
}
