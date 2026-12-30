// Sampler0 高度和材质，Sampler1 着色，Sampler2 眼前的景，Sampler3 地形、街图或山脊线。坐标一律用 1920×1080 的设计稿。
uniform sampler2D Sampler0,Sampler1,Sampler2,Sampler3;
uniform int Page;uniform vec2 Light,Centre;uniform float Reached,Orb;uniform vec4 View,Town;
in vec2 design;out vec4 fragColor;
float h1(vec2 p){p=fract(p*vec2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
vec2 h2(vec2 p){return vec2(h1(p),h1(p+17.17));}
float vn(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h1(i),h1(i+vec2(1,0)),f.x),mix(h1(i+vec2(0,1)),h1(i+vec2(1,1)),f.x),f.y);}
float fb(vec2 p){float s=0.,a=.5;for(int i=0;i<5;i++){s+=a*vn(p);p=p*2.03+vec2(7.1,3.7);a*=.5;}return s;}
/* 碎片：x 到缝的距离，yz 每片随机数 */
vec3 vor(vec2 p){vec2 n=floor(p),f=fract(p),mr,mg;float md=8.;for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){vec2 g=vec2(i,j),q=g+h2(n+g)*.9-f;float d=dot(q,q);if(d<md){md=d;mr=q;mg=g;}}
 md=8.;for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){vec2 g=mg+vec2(i,j),q=g+h2(n+g)*.9-f;if(dot(mr-q,mr-q)>1e-4)md=min(md,dot(.5*(mr+q),normalize(q-mr)));}return vec3(md,h2(n+mg+31.));}
vec3 stN(vec2 p,float k){vec2 e=vec2(1.1,0);vec2 q=vec2(1920.,1080.);float x=texture(Sampler0,(p+e.xy)/q).r-texture(Sampler0,(p-e.xy)/q).r,y=texture(Sampler0,(p+e.yx)/q).r-texture(Sampler0,(p-e.yx)/q).r;return normalize(vec3(-x*k,-y*k,1.));}
vec3 aces(vec3 x){return clamp((x*(2.51*x+.03))/(x*(2.43*x+.59)+.14),0.,1.);}
vec3 gam(vec3 c){return pow(max(c,0.),vec3(1./2.2));}vec3 lin(vec3 c){return pow(c,vec3(2.2));}
vec2 mw(vec2 p){return (p-Centre)/View.z+View.xy;}
float bx(vec2 p,vec2 c,vec2 h,float r){vec2 q=abs(p-c)-h+r;return length(max(q,0.))+min(max(q.x,q.y),0.)-r;}
/* 天下地形：返回 x 高度、y 陆地或近岸、z 深水，法线随高度图一起存 */
void land3(vec2 w,float zm,float k,out vec3 e,out vec3 n){vec4 t=texture(Sampler3,w/14800.+.5);float sea=1.-smoothstep(.55,.75,t.g);e=vec3(t.r,t.g>.75?1.:clamp((t.g-.2)/.6,0.,.55),sea*(1.-smoothstep(.10,.2,t.g))*.45);
 vec2 g=(t.ba-.50196)*2.;n=normalize(vec3(-g*k*pow(zm,-.18),1.));n=normalize(n+vec3(vn(w*.02+3.)-.5,vn(w*.02+9.)-.5,0.)*.5*smoothstep(1.4,4.,zm)*smoothstep(.05,.4,e.x));}
/* 城内街图：x 高度、y 地面、z 屋顶种类 */
void town3(vec2 p,float k,out vec3 e,out vec3 n){vec2 u=(p-Town.xy)/Town.zw;if(u.x<0.||u.y<0.||u.x>1.||u.y>1.){e=vec3(0.);n=vec3(0.,0.,1.);return;}e=texture(Sampler3,u).rgb;vec2 d=vec2(1.7,0.);float x=texture(Sampler3,u+d.xy/Town.zw).r-texture(Sampler3,u-d.xy/Town.zw).r,y=texture(Sampler3,u+d.yx/Town.zw).r-texture(Sampler3,u-d.yx/Town.zw).r;n=normalize(vec3(-x*k,-y*k,1.));}
