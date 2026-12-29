package com.example.yuanxian.client.immortal;

import com.example.yuanxian.client.combat.ImmortalArmPoseBridge;
import com.example.yuanxian.client.combat.ImmortalArmPoseBridge.ArmPose;
import com.example.yuanxian.combat.definition.CombatTestData;
import com.example.yuanxian.equipment.immortal.ImmortalMeshData;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Actual exported sleeves and unchanged shipped IK solves; no Minecraft launch. */
public final class ImmortalFirstPersonArmTest {
    private static final String COMBAT="com.example.yuanxian.client.combat.";
    private record Fixture(ArmPose pose,boolean right,String label) { }
    private static void require(boolean yes,String label){if(!yes)throw new AssertionError(label);}
    private static void near(Vector3f a,Vector3f b,float eps,String label){require(a.distance(b)<eps,label+": "+a+" != "+b);}
    // Reflection keeps the production solver package-private; no test-only production API.
    private static Object call(Object o,String name,Object... args)throws Exception {
        Class<?> type=o instanceof Class<?> c?c:o.getClass();
        for(Method m:type.getDeclaredMethods())if(m.getName().equals(name)&&m.getParameterCount()==args.length) {
            boolean match=true;Class<?>[] ts=m.getParameterTypes();
            for(int i=0;i<args.length;i++)if(args[i]!=null&&!ts[i].isInstance(args[i])&&!(ts[i]==float.class&&args[i] instanceof Float))match=false;
            if(match){m.setAccessible(true);return m.invoke(o instanceof Class<?>?null:o,args);}
        }
        throw new NoSuchMethodException(type+"."+name);
    }
    private static com.google.gson.JsonObject json(Path p)throws Exception{return JsonParser.parseString(Files.readString(p)).getAsJsonObject();}
    private static List<Fixture> fixtures()throws Exception {
        List<Fixture> result=new ArrayList<>();
        var weapons=List.of(CombatTestData.qingfeng(),CombatTestData.lingxiao(),CombatTestData.xuantie());
        var styles=List.of(CombatTestData.basicSword(),CombatTestData.basicSpear(),CombatTestData.basicFist());
        Class<?> geometry=Class.forName(COMBAT+"WeaponGeometry"),swingType=Class.forName(COMBAT+"FirstPersonSwing");
        Class<?> ik=Class.forName(COMBAT+"FirstPersonArmIk"),lagType=Class.forName(COMBAT+"FirstPersonArmLag");
        for(int w=0;w<weapons.size();w++) {
            Object mesh=call(geometry,"parse",json(CombatTestData.assetPath(weapons.get(w).geometry())));
            Object swing=call(swingType,"parse",json(CombatTestData.assetPath(weapons.get(w).firstPersonRig())),styles.get(w),mesh);
            Object rig=call(swing,"rig");List<Object> poses=new ArrayList<>();poses.add(call(swing,"neutral"));
            List<Vector3f> lags=new ArrayList<>();lags.add(new Vector3f());
            for(Object move:(List<?>)call(swing,"moves"))for(float fraction:new float[]{0,.5f,1}) {
                float tick=((Number)call(move,"totalTicks")).floatValue()*fraction;
                poses.add(call(move,"sample",tick));lags.add((Vector3f)call(lagType,"offset",swing,move,tick));
            }
            for(int p=0;p<poses.size();p++)for(HumanoidArm arm:HumanoidArm.values()) {
                Object solved=call(ik,"solve",arm,0f,swing,poses.get(p),lags.get(p));
                result.add(new Fixture((ArmPose)call(ImmortalArmPoseBridge.class,"snapshot",solved,call(rig,"arm")),
                        arm==HumanoidArm.RIGHT,weapons.get(w).firstPersonRig()+"/"+p+"/"+arm));
                Optional<?> off=(Optional<?>)call(ik,"solveOffHand",arm,0f,swing,poses.get(p));
                if(off.isPresent())result.add(new Fixture((ArmPose)call(ImmortalArmPoseBridge.class,"snapshot",call(off.get(),"arm"),call(rig,"offArm")),
                        arm!=HumanoidArm.RIGHT,"off/"+weapons.get(w).firstPersonRig()+"/"+p));
            }
        }
        return result;
    }
    private static Vector3f mirror(Vector3f p){return new Vector3f(-p.x,p.y,p.z);}
    private static Quaternionf mirror(Quaternionf q){return new Quaternionf(q.x,-q.y,-q.z,q.w);}

    @Test public void solvedJointsMirrorsAndContinuity()throws Exception {
        var fixtures=fixtures();
        for(Fixture f:fixtures)for(boolean slim:new boolean[]{false,true}) {
            var warp=new ImmortalArmDeformation(f.pose,slim,f.right);float c=(f.right?-1:1)*(slim?.5f:1);
            near(warp.position(c,ImmortalArmPoseBridge.SHOULDER_Y,0),f.pose.shoulder(),2e-5f,"shoulder "+f.label);
            near(warp.position(c,ImmortalArmPoseBridge.ELBOW_Y,0),f.pose.elbow(),2e-5f,"elbow "+f.label);
            near(warp.position(c,ImmortalArmPoseBridge.WRIST_Y,0),f.pose.wrist(),2e-5f,"wrist "+f.label);
            for(float y:new float[]{-2,3,4,5,5.75f,6.75f,7.75f,10}) {
                near(warp.position(c+2,y-.0001f,1),warp.position(c+2,y+.0001f,1),.001f,"joint discontinuity");
                float width=warp.position(c+2,y,0).distance(warp.position(c-2,y,0));
                require(Math.abs(width-f.pose.thickness()/4)<2e-5f,"collapsed cross section");
            }
            Vector3f saved=f.pose.shoulder();f.pose.shoulder().zero();near(saved,f.pose.shoulder(),2e-5f,"mutable snapshot");
            var p=f.pose;var mirrored=new ArmPose(mirror(p.shoulder()),mirror(p.elbow()),mirror(p.wrist()),mirror(p.upper()),mirror(p.forearm()),mirror(p.fist()),p.thickness());
            var other=new ImmortalArmDeformation(mirrored,slim,!f.right);
            near(mirror(warp.position(c+1.3f,4.2f,1.7f)),other.position(-c-1.3f,4.2f,1.7f),2e-5f,"double mirror");
        }
        System.out.println("PASS actual IK snapshots="+fixtures.size()+" x 2 profiles: joints, continuity, section width, mirrors, immutable bridge");
    }

    private static List<ImmortalMeshData> meshes()throws Exception {
        List<ImmortalMeshData> result=new ArrayList<>();
        try(var paths=Files.list(Path.of("src/main/resources/assets/yuanxian/immortal_equipment"))) {
            for(Path path:paths.filter(p->p.toString().endsWith(".json")).sorted().toList()) {
                if(!json(path).has("surfaces"))continue;
                try(var reader=Files.newBufferedReader(path)){result.add(ImmortalMeshData.parse(reader));}
            }
        }
        require(result.size()==16,"missing looks");return result;
    }
    private static Vector3f corner(float[] quads,int at,int index){int k=at+3+index*5;return new Vector3f(quads[k],quads[k+1],quads[k+2]);}

    @Test public void everySleeveKeepsUvAlphaAndNormalsThroughTheRenderSink()throws Exception {
        var fixtures=fixtures();long faces=0;
        for(var data:meshes())for(boolean slim:new boolean[]{false,true})for(boolean right:new boolean[]{false,true}) {
            int matched=0;
            for(Fixture f:fixtures) {
                if(f.right!=right||matched++%17!=0)continue;
                var warp=new ImmortalArmDeformation(f.pose,slim,right);
                for(var surface:data.surfaces()) {
                    if(!surface.fits(slim)||!surface.bone().equals(right?"right_arm":"left_arm"))continue;
                    float[] quads=surface.quads();
                    Capture target=new Capture();PoseStack outer=new PoseStack();outer.translate(.2,-.3,.1);
                    var sink=ImmortalFirstPersonArm.consumer(target,warp,outer.last());
                    ImmortalMeshRenderer.quads(new PoseStack().last(),sink,quads,0x123456,Math.round(.37f*255)<<24|0xffffff,false);
                    int count=quads.length/ImmortalMeshData.STRIDE*4;
                    require(target.points.size()==count,"face count changed");
                    for(int i=0;i<count;i++) {
                        int at=i/4*ImmortalMeshData.STRIDE,k=at+3+i%4*5;Vector3f p=corner(quads,at,i%4);
                        near(target.points.get(i),warp.position(p.x,p.y,p.z).add(.2f,-.3f,.1f),2e-5f,"sink position "+data.setId());
                        require(target.uvs.get(i).equals(List.of(quads[k+3],quads[k+4])),"UV changed");
                        Vector3f n=warp.normal(p.x,p.y,p.z,quads[at],quads[at+1],quads[at+2]);
                        require(n.isFinite()&&Math.abs(n.length()-1)<1e-3f,"invalid deformed normal "+data.setId());
                    }
                    require(target.alpha==Math.round(.37f*255)&&target.light==0x123456,"alpha/light changed");
                    ImmortalMeshRenderer.quads(new PoseStack().last(),sink,quads,0,-1,true);
                    require(target.points.size()==2*count,"glint geometry changed");faces+=count/4;
                }
            }
        }
        System.out.println("PASS sleeve quads="+faces+": UV, alpha/light, glint, finite normals");
    }

    @Test public void normalsFollowJacobianAndOuterPose() {
        var pose=new ArmPose(new Vector3f(),new Vector3f(.2f,.25f,0),new Vector3f(.3f,.1f,.15f),
                new Quaternionf().rotationZ(-.6f),new Quaternionf().rotationX(.7f),new Quaternionf().rotationX(.4f),.5f);
        var warp=new ImmortalArmDeformation(pose,false,true);float x=.1f,y=4.3f,z=.5f,h=.005f;
        Vector3f tx=warp.position(x+h,y,z).sub(warp.position(x-h,y,z)).normalize();
        Vector3f ty=warp.position(x,y+h,z).sub(warp.position(x,y-h,z)).normalize();
        Vector3f n=warp.normal(x,y,z,0,0,1);
        require(Math.abs(n.dot(tx))<.001f&&Math.abs(n.dot(ty))<.001f,"normal misses derivative");
        Capture target=new Capture();PoseStack outer=new PoseStack();outer.scale(2,1,.5f);outer.mulPose(new Quaternionf().rotationY(.6f));
        ImmortalFirstPersonArm.consumer(target,warp,outer.last()).addVertex(x/16,y/16,z/16).setNormal(0,0,1);
        Capture expected=new Capture();expected.setNormal(outer.last(),n.x,n.y,n.z);
        near(target.normal,expected.normal,2e-5f,"outer normal");
        System.out.println("PASS inverse-transpose warp normals and outer view normal transform");
    }

    @Test public void tessellationPreservesOriginalSurfacesAndUv()throws Exception {
        long originals=0,pieces=0;
        for(var data:meshes())for(var surface:data.surfaces()) {
            if(!surface.bone().endsWith("_arm"))continue;
            float[] quads=surface.quads();
            for(int at=0;at<quads.length;at+=ImmortalMeshData.STRIDE) {
                float[] source=Arrays.copyOfRange(quads,at,at+ImmortalMeshData.STRIDE),split=ImmortalArmTessellation.split(source);
                Vector3f a=corner(source,0,0),n=corner(source,0,1).sub(a).cross(corner(source,0,2).sub(a));
                double area=0,sum=0;
                for(int half=0;half<2;half++)area+=corner(source,0,1+half).sub(a).cross(corner(source,0,2+half).sub(a)).length()/2;
                for(int s=0;s<split.length;s+=ImmortalMeshData.STRIDE) {
                    float low=Float.POSITIVE_INFINITY,high=Float.NEGATIVE_INFINITY;
                    for(int c=0;c<4;c++) {
                        Vector3f at0=corner(split,s,c);
                        require(Math.abs(new Vector3f(at0).sub(a).dot(n))/n.length()<.02,"subdivision left original plane");
                        // 水平切线只会在原来的四条边上产生新点，位置和贴图坐标都应落在边上。
                        require(edgeDistance(source,Arrays.copyOfRange(split,s+3+c*5,s+8+c*5))<1e-3,"subdivision changed position or UV");
                        low=Math.min(low,at0.y);high=Math.max(high,at0.y);
                    }
                    for(int half=0;half<2;half++) {
                        Vector3f p=corner(split,s,0),q=corner(split,s,1+half).sub(p),r=corner(split,s,2+half).sub(p),cross=q.cross(r);
                        require(cross.dot(n)>-1e-5,"subdivision reversed winding");sum+=cross.length()/2;
                    }
                    if(low<ImmortalArmPoseBridge.WRIST_Y+1&&high>ImmortalArmPoseBridge.SHOULDER_Y)
                        require(high-low<.50001f,"sparse elbow face remains");
                    pieces++;
                }
                require(Math.abs(sum-area)<Math.max(2e-4,area*2e-4),"subdivision changed surface area");originals++;
            }
        }
        System.out.println("PASS arm quads="+originals+" pieces="+pieces+": plane/area/winding/UV and half-pixel elbow sampling");
    }
    private static double edgeDistance(float[] quad,float[] point) {
        double best=Double.POSITIVE_INFINITY;
        for(int e=0;e<4;e++) {
            int i=3+e*5,j=3+(e+1)%4*5;double along=0,length=0,distance=0;
            for(int k=0;k<5;k++){double d=quad[j+k]-quad[i+k];along+=d*(point[k]-quad[i+k]);length+=d*d;}
            double t=Math.clamp(along/length,0,1);
            for(int k=0;k<5;k++){double d=quad[i+k]+t*(quad[j+k]-quad[i+k])-point[k];distance+=d*d;}
            best=Math.min(best,Math.sqrt(distance));
        }
        return best;
    }
    static final class Capture implements VertexConsumer {
        final List<Vector3f> points=new ArrayList<>();final List<List<Float>> uvs=new ArrayList<>();int alpha,light;Vector3f normal;
        public VertexConsumer addVertex(float x,float y,float z){points.add(new Vector3f(x,y,z));return this;}
        public VertexConsumer setColor(int r,int g,int b,int a){alpha=a;return this;}
        public VertexConsumer setUv(float u,float v){uvs.add(List.of(u,v));return this;}
        public VertexConsumer setUv1(int u,int v){return this;}
        public VertexConsumer setUv2(int u,int v){light=u|(v<<16);return this;}
        public VertexConsumer setNormal(float x,float y,float z){normal=new Vector3f(x,y,z);return this;}
    }
    @Test public void bothArmsShareOneSinkWithoutStaleBinding()throws Exception {
        var fixtures=fixtures();
        var rightPose=fixtures.stream().filter(f->f.right).findFirst().orElseThrow();
        var leftPose=fixtures.stream().filter(f->!f.right).reduce((a,b)->b).orElseThrow();
        var right=new ImmortalArmDeformation(rightPose.pose,false,true);
        var left=new ImmortalArmDeformation(leftPose.pose,true,false);
        var draw=new ImmortalArmDraw(Map.of("right_arm",right,"left_arm",left));
        require(draw.includes("right_arm")&&draw.includes("left_arm")&&!draw.includes("body"),"arm filter leaked");
        Capture out=new Capture();PoseStack poses=new PoseStack();
        var sink=ImmortalFirstPersonArm.consumer(out,draw,poses.last());
        for(String bone:List.of("right_arm","left_arm","right_arm")) {
            draw.bind(poses,bone);
            sink.addVertex(.1f,.3f,.05f).setNormal(0,0,1);
            var warp=bone.equals("right_arm")?right:left;
            near(out.points.getLast(),warp.position(1.6f,4.8f,.8f),2e-5f,"stale shared arm sink");
            near(out.normal,warp.normal(1.6f,4.8f,.8f,0,0,1),2e-5f,"stale shared arm normal");
        }
        var next=new ImmortalArmDraw(Map.of("right_arm",right));
        require(!next.includes("left_arm"),"released off arm survived next draw");
        System.out.println("PASS one shared dual-arm sink: bone filters, independent poses/normals, no released off-arm binding");
    }
    public static void main(String[] args)throws Exception {
        var test=new ImmortalFirstPersonArmTest();test.solvedJointsMirrorsAndContinuity();
        test.everySleeveKeepsUvAlphaAndNormalsThroughTheRenderSink();test.normalsFollowJacobianAndOuterPose();
        test.tessellationPreservesOriginalSurfacesAndUv();
        test.bothArmsShareOneSinkWithoutStaleBinding();
    }
}
