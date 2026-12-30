#version 150

#moj_import <yuanxian:hmenu_common.glsl>

const float FL=930.;
float rg(float x,float s,float sd,float a){return a*(fb(vec2(x/s,sd))*1.0+.35*vn(vec2(x/s*3.7,sd+4.))-.2);}
/* 彩光：贝片随光和角度变色，压低饱和度 */
vec3 iri(float t){vec3 c=.5+.5*cos(6.2832*(t+vec3(.0,.36,.64)));return mix(vec3(.80,.84,.84),c*vec3(1.06,1.,1.08)+.12,.50);}
vec4 shell(vec2 p,float s,vec3 l,vec3 tint,float edge){vec3 v=vor(p/s);vec2 t=(v.yz-.5);float g=fb(p*.0075)*1.5+vn(p*.05+v.zy*3.)*.05;
 float ph=g+v.y*.16+dot(l.xy,vec2(.7,.5))*.55+dot(t,l.xy)*.35;vec3 c=iri(ph);
 float f=max(dot(normalize(vec3(t*.55,1.)),normalize(vec3(l.xy*.62,1.))),0.);f=.16+1.05*pow(f,6.);
 float w=.94+.07*sin((p.x*.55+p.y)*.30+g*26.);float k=smoothstep(.0,edge,v.x);return vec4(c*tint*f*w*mix(.42,1.,k),1.);}
vec3 shellU(vec2 p,vec3 l,vec3 tint){float g=fb(p*.010)*1.3;vec3 c=.5+.5*cos(6.2832*(g+dot(l.xy,vec2(.6,.5))*.5+dot(p,vec2(.0031,.0044))+vec3(0.,.36,.64)));float w=.93+.08*sin((p.x*.5+p.y)*.42+g*22.);float wt=smoothstep(.55,.85,min(tint.r,min(tint.g,tint.b)));return mix(vec3(1.),c*1.25+.05,mix(.24,.52,wt))*tint*w*(.60+.42*exp(-dot(l.xy,l.xy)*.35));}
/* 金丹：带珠光的金珠 */
vec4 pearl(vec2 p,vec2 c,float r,vec3 l){vec2 d=(p-c)/r;float q=dot(d,d);float a=1.-smoothstep(.985,1.01,sqrt(q));if(q>=1.02)return vec4(0.);float z=sqrt(max(1.-q,0.));vec3 n=vec3(d,z);vec3 L1=normalize(vec3(clamp((Light-c)/900.,-1.2,1.2)+vec2(-.35,-.55),.85));
 float df=max(dot(n,L1)*.6+.4,0.);float fr=pow(1.-z,2.2);vec3 h=normalize(L1+vec3(0,0,1.));float sp=pow(max(dot(n,h),0.),90.)*1.1+pow(max(dot(n,h),0.),14.)*.22;
 float sw=fb(vec2(atan(d.y,d.x)*1.2+length(d)*3.5,length(d)*3.)+l.xy*.15);vec3 b=mix(vec3(.30,.10,.02),vec3(1.0,.66,.24),df*df)*(.82+.4*sw);b+=iri(sw*1.6+z*.9+l.x*.4)*fr*.42*vec3(1.,.85,.95);b+=vec3(1.,.94,.82)*sp;b+=vec3(.55,.24,.06)*smoothstep(.55,1.,d.y*.7+.35)*.35*(1.-z);return vec4(b,a);}
void land(vec2 p,vec3 l,out vec3 col,out float cov){col=vec3(0.);cov=0.;
 vec2 m=p-vec2(566.,392.);float r=length(m);float md=1.-smoothstep(278.,280.,r);
 float z[4];z[0]=700.-rg(p.x+40.,250.,3.1,330.)+abs(p.x-560.)*.05;z[1]=812.-rg(p.x+300.,200.,8.3,290.);z[2]=880.-rg(p.x,170.,14.2,190.)-40.*smoothstep(700.,1100.,p.x);z[3]=944.-rg(p.x+90.,120.,21.4,110.);
 int k=-1;for(int i=3;i>=0;i--)if(p.y>z[i]){k=i;break;}
 float side=(1.-smoothstep(800.,1180.,p.x))*(.07+.93*smoothstep(105.,330.,p.x));
 if(k<0){if(md>0.){vec4 s=shell(p,34.,l,vec3(1.03,.98,.90),.02);col=mix(vec3(dot(s.rgb,vec3(.33))),s.rgb,.62)*vec3(1.05,1.,.93)*(.46+.62*smoothstep(300.,-260.,m.y));cov=md;}
  else{vec2 g=floor(p/64.);float q=h1(g+3.);vec2 c=(g+.15+.7*h2(g))*64.;float d=length(p-c);float R0=.7+1.5*h1(g+8.)*h1(g+8.);float a=step(.55,q)*(1.-smoothstep(R0,R0+1.,d));col=iri(q*7.+l.x)*(.35+.8*h1(g+5.));cov=a*side;}}
 else{float d=p.y-z[k];vec3 t=k==0?vec3(.30,.42,.66):k==1?vec3(.26,.56,.62):k==2?vec3(.46,.66,.56):vec3(.60,.52,.70);
  /* 山脊一条整片贝，往下化成洒粉 */
  float dp=k==3?46.:k==0?170.:130.;float f=clamp(d/dp,0.,1.);vec4 e=shell(p+float(k)*70.,15.,l,t*1.12,.045);
  float grain=h1(floor(p/1.7)+float(k)*9.);float g2=vn(p*.23+float(k)*5.);float keep=smoothstep(f*1.12-.06,f*1.12+.05,1.02-.62*pow(grain,.8)-.40*g2);float solid=1.-smoothstep(.05,.26,f+.10*(g2-.5));
  cov=max(solid,keep*(1.-smoothstep(.55,1.,f)))*side;col=e.rgb*mix(1.12,.26,pow(f,.7));float lip=1.-smoothstep(.6,2.4,d);col=mix(col,iri(p.x*.004+l.x*.6)*(t+.35),lip*.8);cov=max(cov,lip*side*.95);}
}
const float OX=176.;
void mapA(vec2 p,vec3 l,vec3 V,out vec3 col,out float cov){vec3 e;vec3 n;col=vec3(0.);cov=0.;vec3 ld=normalize(vec3(clamp(l.xy,-.9,.9)*.55+vec2(-.42,-.55),.62));
 if(View.w>.5){town3(p,4.,e,n);float lit=max(dot(n,ld),0.);vec2 g=floor(p/1.5);float g4=h1(g+4.);
  if(e.b>.90){col=shellU(p*1.4,l,vec3(.50,.95,.90))*(.22+.85*lit*lit);cov=1.;}
  else if(e.b>.71){col=shellU(p*1.2,l,vec3(.52,.70,.98))*(.20+.85*lit*lit);cov=1.;}
  else if(e.b>.52){col=shellU(p,l,vec3(.96,.93,.88))*(.16+.85*lit*lit);cov=1.;}
  if(e.b>.52)col=mix(vec3(dot(col,vec3(.33))),col,.42);
  else if(e.b>.31){col=mix(vec3(.46,.24,.08),vec3(1.,.79,.44),lit)*(.10+.80*lit*lit)*(.82+.30*g4);cov=1.;}
  else if(e.b>.10){col=vec3(.16,.34,.23)*(.10+.62*lit*lit);cov=1.;}
  else if(e.g>.2){col=mix(vec3(.013,.0095,.011),vec3(.030,.021,.017),smoothstep(.5,.95,e.g));cov=1.;}
  return;}
 vec2 w=mw(p);float zm=View.z/.0665;land3(w,zm,3.2,e,n);float dn=vn(w*.012)+.5*vn(w*.027);
 float rd=length(w)/7230.;if(rd>1.)return;float out1=1.-smoothstep(.93,1.,rd)*.75;float lit=max(dot(n,ld),0.);float hh=e.r;
 if(e.g>.75){/* 平滑的淡金起伏：低地留漆色，只有山脊受光面见金 */
  float hi=smoothstep(.14,.80,hh),sl=smoothstep(.66,.98,lit);float tone=.012*smoothstep(.3,.7,lit)+.045*hi+.30*sl*hi;
  vec3 gold=mix(vec3(.62,.44,.30),vec3(1.,.84,.58),smoothstep(.02,.26,tone));
  col=vec3(.0105,.0072,.0088)+gold*tone*(.93+.14*vn(p*.9));cov=out1;}
 else{float sh=smoothstep(0.,.55,e.g);float g=fb(w*.00030+l.xy*.10);vec3 c=iri(g*1.25+.42+l.x*.25);c=mix(vec3(.16,.42,.46),c*vec3(.42,.62,.72),.55);
  col=c*mix(.105,.235,sh)*(1.-.25*e.b);cov=.96*out1;}
}
float rz(int i,float x){ivec2 a=ivec2(clamp(int(x),0,1918),i);vec2 u=texelFetch(Sampler3,a,0).rg,v=texelFetch(Sampler3,a+ivec2(1,0),0).rg;vec2 k=vec2(65280.,255.)/65535.*1080.;return mix(dot(u,k),dot(v,k),fract(x));}
void mountA(vec2 p,vec3 l,out vec3 col,out float cov){col=vec3(0.);cov=0.;if(p.x<110.||p.x>1345.||p.y>806.)return;float side=smoothstep(110.,230.,p.x)*(1.-smoothstep(1240.,1345.,p.x));int k=-1;float z=0.;for(int i=0;i<5;i++){z=rz(i,p.x);if(p.y>z){k=i;break;}}
 if(k<0){vec2 m=p-vec2(OX+640.,196.);float r=length(m),md=1.-smoothstep(118.,119.5,r);if(md>0.){vec4 s=shell(p,22.,l,vec3(1.03,.98,.90),.03);col=mix(vec3(dot(s.rgb,vec3(.33))),s.rgb,.62)*vec3(1.05,1.,.93)*(.40+.5*smoothstep(110.,-110.,m.y));cov=md;}
  else{vec2 g=floor(p/64.);float q=h1(g+3.);vec2 c=(g+.15+.7*h2(g))*64.;float d=length(p-c),R0=.7+1.5*h1(g+8.)*h1(g+8.);cov=step(.5,q)*(1.-smoothstep(R0,R0+1.,d))*side;col=iri(q*7.+l.x)*(.35+.8*h1(g+5.));}return;}
 float d=p.y-z;float on=float(k)<=Reached?1.:0.;vec3 t=k==0?vec3(.42,.62,.50):k==1?vec3(.26,.56,.62):k==2?vec3(.72,.56,.28):k==3?vec3(.34,.40,.62):vec3(.58,.48,.70);
 float f=clamp(d/(k==0?92.:84.),0.,1.);vec4 e=shell(p+float(k)*70.,14.,l,t*1.05,.05);float gr=h1(floor(p/1.7)+float(k)*9.),g2=vn(p*.23+float(k)*5.);float keep=smoothstep(f*1.12-.06,f*1.12+.05,1.02-.62*pow(gr,.8)-.40*g2);float solid=1.-smoothstep(.02,.20,f+.10*(g2-.5));
 cov=max(solid,keep*(1.-smoothstep(.5,1.,f)))*side;col=e.rgb*mix(.80,.18,pow(f,.7));if(on<.5){float q=dot(col,vec3(.33));col=mix(vec3(q),col,.35)*.20;}
 float lip=1.-smoothstep(.6,2.4,d);col=mix(col,iri(p.x*.004+l.x*.6)*(t+.35)*mix(.30,1.,on),lip*.8);cov=max(cov,lip*side*.95);cov*=1.-smoothstep(770.,805.,p.y);}
void main(){vec2 p=design;vec2 uv=p/vec2(1920.,1080.);
 vec3 N=stN(p,5.5);vec3 l=vec3((Light-p)/900.,.8);vec3 V=normalize(vec3((uv-.5)*vec2(1.15,.62),1.));
 vec4 q0=texture(Sampler0,uv),t=texture(Sampler1,uv);vec3 m=q0.gba;float hh=q0.r;float fl=step(FL,p.y)*(Page==0?1.:0.);
 vec2 und=vec2(fb(p*.0022)-.5,fb(p*.0022+9.)-.5)*.10;vec3 n=normalize(N+vec3(und+(fl>0.?vec2(0.,.0):vec2(0.)),0.));
 vec3 r=reflect(-V,n);
 /* 漆：黑里透一点红，倒角处磨出朱漆底 */
 float slope=clamp(length(N.xy)*1.25,0.,1.);vec3 lac=vec3(.0062,.0040,.0052)+vec3(.010,.0014,.0016)*fb(p*.006);lac=mix(lac,vec3(.17,.012,.008),smoothstep(.10,.75,slope)*.85);
 vec2 lp=(Light/vec2(1920.,1080.)-.5)*vec2(.9,.5);
 float s1=exp(-pow(length((r.xy-lp+vec2(.05,-.02))*vec2(1.,1.5))/.30,2.));float bar=exp(-pow((r.x*.86-r.y*.5+.40-lp.x*.5)/.055,2.))*smoothstep(.5,-.4,r.y);
 vec3 spec=vec3(.55,.68,.88)*(.034*s1+.024*bar)+vec3(1.,.93,.84)*pow(max(dot(n,normalize(vec3(l.xy,1.4))),0.),260.)*.0;
 float e2=pow(clamp(dot(normalize(vec3(-.55,-.8,.55)),N),0.,1.),9.)*smoothstep(.05,.3,slope);spec+=vec3(.85,.9,1.)*e2*.40;
 vec3 col=lac+spec;
 /* 山月，漆地倒影 */
 vec3 lc;float cv;if(Page==0&&p.x<1240.){vec2 q=p;float at=1.;if(fl>0.){q.y=2.*FL-p.y;q.x+=sin(p.y*.7+fb(p*.02)*6.)*(p.y-FL)*.03;at=.16*(1.-smoothstep(0.,150.,p.y-FL));}land(q,l,lc,cv);col=mix(col,lc+spec*.5,cv*at*(1.-smoothstep(.0,.35,slope))*(1.-smoothstep(.49,.44,hh)));
  if(fl>0.)col+=vec3(.012,.014,.018)*(1.-smoothstep(0.,130.,p.y-FL))*(1.-smoothstep(900.,1300.,p.x));}
 if(Page==2){vec2 q=p-vec2(951.,402.);float r=length(q*vec2(.86,1.));float bd=exp(-pow((q.y*.86+q.x*.42-30.+90.*(fb(p*.004)-.5))/150.,2.));vec2 g=floor(p/2.1);float gr=h1(g);float dn=bd*(.012+.055*fb(p*.011))*smoothstep(1330.,1200.,p.x)*smoothstep(540.,640.,p.x)*smoothstep(790.,690.,p.y);float c=step(1.-dn,gr)*step(.45,hh)*step(hh,.52);col=mix(col,iri(h1(g+3.)+l.x)*(.12+.75*pow(h1(g+9.),2.)),c);col+=vec3(.030,.034,.044)*exp(-r*r/60000.);}
 if(Page==3||Page==4){vec3 lc;float cv;if(Page==3)mapA(p,l,V,lc,cv);else mountA(p,l,lc,cv);float hide=smoothstep(.485,.455,hh)+smoothstep(.512,.535,hh);if(Page==3){cv*=smoothstep(130.,225.,p.x)*(1.-smoothstep(1275.,1332.,p.x));if(View.w<.5)cv*=(1.-.93*(1.-smoothstep(-4.,30.,bx(p,vec2(471.,960.),vec2(300.,38.),38.))))*(1.-.93*(1.-smoothstep(-4.,30.,bx(p,vec2(334.,105.),vec2(132.,22.),18.))))*(1.-.93*(1.-smoothstep(-4.,30.,bx(p,vec2(1254.,895.),vec2(36.,98.),36.))));}col=mix(col,lc+spec*.35,cv*(1.-clamp(hide,0.,1.)*.97));}
 if(Page==5){vec2 g=floor(p/64.);float q=h1(g+3.);vec2 c=(g+.15+.7*h2(g))*64.;float d=length(p-c),R0=.6+1.1*h1(g+8.)*h1(g+8.);col+=iri(q*7.+l.x)*(.2+.5*h1(g+5.))*step(.72,q)*(1.-smoothstep(R0,R0+1.,d))*step(.49,hh)*step(hh,.51);}
 /* 界面上的贝片：图标、丝线、进度 */
 if(Page==1){vec2 c=vec2(1468.,322.);float d=length(p-c);if(d<206.){vec3 v=vor(p/30.);vec3 s=shellU(p,l,vec3(.95))*mix(.55,1.,smoothstep(0.,.03,v.x))*(.85+.3*v.y);s=mix(vec3(dot(s,vec3(.33))),s,.55);col=mix(col,s*.050+spec*.6,(1.-smoothstep(203.,205.,d)));col*=1.-.5*smoothstep(150.,40.,d);}}
 if(m.r>.002){vec2 e=N.xy;float bv=dot(e,normalize(vec2(-.6,-.8)));vec3 sc=shellU(p,l,pow(lin(t.rgb),vec3(1.28))*1.5)*(1.+clamp(bv,-.7,.9)*.85);col=mix(col,sc+spec*.5+vec3(1.,.97,.92)*smoothstep(.25,.8,bv)*.25,clamp(m.r,0.,1.));}
 if(Page==0&&Orb>.5){vec2 c=vec2(1266.,470.);float d=length(p-c);col+=vec3(.42,.20,.05)*.16*exp(-pow(max(d-80.,0.)/46.,1.3));vec4 q=pearl(p,c,84.,l);col=mix(col,q.rgb,q.a);}
 float w=m.g*(1.-m.r);vec3 wc=iri(p.x*.0016+p.y*.0021+l.x*.7+l.y*.4)*(.26+.55*s1+.35*bar);col=mix(col,wc,clamp(w,0.,1.)*.95);
 col+=lin(t.rgb)*m.b*1.2;
 col*=1.-.30*pow(length((uv-.5)*vec2(1.1,1.)),2.2);
 fragColor=vec4(gam(aces(col*1.55))+(h1(gl_FragCoord.xy)-.5)/255.,1.);}
