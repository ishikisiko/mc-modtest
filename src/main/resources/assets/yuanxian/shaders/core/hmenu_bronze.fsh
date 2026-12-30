#version 150

#moj_import <yuanxian:hmenu_common.glsl>

vec3 back(vec2 u){u.y=1.-u.y;vec2 s=vec2(.0088,.0156);vec3 c=vec3(0.);float w=0.;for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){float k=(i==0?2.:1.)*(j==0?2.:1.);c+=k*texture(Sampler2,u+vec2(i,j)*s).rgb;w+=k;}return c/w;}
vec3 mirror(vec2 u){u.y=1.-u.y;vec2 s=vec2(.0021,.0037);vec3 c=texture(Sampler3,u).rgb*4.;c+=(texture(Sampler3,u+vec2(s.x,0.)).rgb+texture(Sampler3,u-vec2(s.x,0.)).rgb+texture(Sampler3,u+vec2(0.,s.y)).rgb+texture(Sampler3,u-vec2(0.,s.y)).rgb)*2.;c+=texture(Sampler3,u+s).rgb+texture(Sampler3,u-s).rgb+texture(Sampler3,u+vec2(s.x,-s.y)).rgb+texture(Sampler3,u+vec2(-s.x,s.y)).rgb;return c/16.;}
vec3 env(vec3 r,vec2 lp){float s1=exp(-pow(length((r.xy-lp)*vec2(1.,1.25))/.42,2.)),s2=exp(-pow(length((r.xy+lp*.6-vec2(.75,.35))*vec2(1.,.7))/.34,2.));float hz=smoothstep(.55,-.6,r.y);
 return vec3(.035,.032,.034)+vec3(.95,.90,.80)*s1*1.25+vec3(.42,.55,.72)*s2*.42+vec3(.16,.17,.19)*hz;}
void main(){vec2 p=design;vec2 uv=p/vec2(1920.,1080.);
 vec2 mc=Page==0?vec2(960.,548.):vec2(480.,540.);float RO=556.,RF=Page==0?388.:0.;vec2 d=p-mc;float r=length(d);float sh2=0.;if(Page==1){vec2 c2=vec2(1204.,226.);float q=length(p-c2);sh2=smoothstep(190.,110.,length(p-c2-vec2(8.,16.)));if(q<136.){d=p-c2;r=q;RO=132.;}}vec2 rd=d/max(r,1.),tg=vec2(-rd.y,rd.x);
 vec4 q0=texture(Sampler0,uv),t=texture(Sampler1,uv);vec3 m=q0.gba;float hh=q0.r;vec3 N=stN(p,6.5);vec2 lp=(Light/vec2(1920.,1080.)-.5)*vec2(1.3,.9);vec3 V=normalize(vec3((uv-.5)*vec2(1.2,.68),1.));
 /* 背景：眼前的景，压暗虚化 */
 vec3 bg=lin(back(uv));float bl=dot(bg,vec3(.3,.6,.1));bg=mix(vec3(bl),bg,.45)*vec3(1.08,1.,.92);bg*=.075+.045*smoothstep(700.,0.,p.y);bg*=1.-.55*pow(length((uv-.5)*vec2(1.2,1.)),2.);
 float sh=smoothstep(RO+90.,RO-20.,length(d-vec2(14.,26.)));bg*=(1.-.72*(RO>500.?sh:0.))*(1.-.6*sh2);
 bool pl=Page>=2;float sd=0.;if(pl){sd=bx(p,vec2(912.,540.),vec2(876.,508.),20.);bg/=(1.-.72*sh)*(1.-.6*sh2);bg*=1.-.78*smoothstep(80.,-20.,bx(p-vec2(10.,24.),vec2(912.,540.),vec2(876.,508.),30.));rd=vec2(0.,1.);tg=vec2(1.,0.);r=100.;}
 vec3 col=bg;float cov=pl?1.-smoothstep(-1.,.8,sd):1.-smoothstep(RO-1.2,RO+.6,r);
 if(cov>0.){float lathe=pl?(vn(vec2(p.y*1.7,p.x*.013))-.5)*.10+(vn(vec2(p.y*.4,p.x*.004+9.))-.5)*.05:(vn(vec2(r*1.9,3.))-.5)*.10+(vn(vec2(r*.31,7.))-.5)*.05;vec3 n=normalize(N+vec3(rd*lathe,0.)+vec3((fb(p*.012)-.5),(fb(p*.012+5.)-.5),0.)*.05);vec3 rf=reflect(-V,n);
  float edge=pl?smoothstep(-11.,0.,sd):smoothstep(RO-16.,RO,r);if(pl){vec2 q=(p-vec2(912.,540.))/vec2(876.,508.);rd=abs(q.x)>abs(q.y)?vec2(sign(q.x),0.):vec2(0.,sign(q.y));}n=normalize(n+vec3(rd*edge*1.3,0.));rf=reflect(-V,n);
  vec3 h=normalize(vec3(lp*.9,1.));float an=pow(max(1.-pow(dot(vec3(tg,0.),h)*1.9,2.),0.),5.);
  if(pl)an=.22+.30*an;float cav=smoothstep(.505,.40,hh);float pt=fb(p*.018+3.);float ptn=pl?clamp(1.+(pt-.5)*.10-smoothstep(.53,.61,hh)*1.02,0.,1.):clamp(.93+cav*.2+(pt-.5)*.35-smoothstep(.525,.58,hh)*1.15,0.,1.);
  vec3 F=mix(vec3(.90,.72,.46),vec3(.92,.86,.74),.35);vec3 met=F*(env(rf,lp)*(.55+.75*an)+.02);
  vec3 pat=mix(vec3(.013,.013,.014),vec3(.026,.025,.022),pt)+vec3(.035,.075,.066)*pow(max(pt-.52,0.)*2.4,1.5)*.5*cav;pat+=env(rf,lp)*vec3(.085,.076,.062)*(.35+1.1*an)*(1.-.85*cav)*(pl?.8:1.);if(pl)pat+=vec3(.030,.066,.058)*pow(max(fb(p*.006+7.)-.50,0.)*2.6,1.6)*.55;
  col=mix(met,pat,ptn);float slope=clamp(length(N.xy)*1.2,0.,1.);float hl=dot(N.xy,normalize(vec2(-.55,-.8)));col+=vec3(1.,.93,.80)*smoothstep(.10,.55,hl)*.30;col*=1.-.55*smoothstep(.05,.5,-hl);
  /* 铸在铜上的地形 */
  if(Page==3){float fm=1.-smoothstep(-1.,.5,bx(p,vec2(639.,540.),vec2(573.,474.),10.));float hide=clamp(smoothstep(.415,.385,hh)+smoothstep(.545,.565,hh),0.,1.);if(fm*(1.-hide)>.002){vec3 e;vec3 nt;vec3 ld=normalize(vec3(clamp(lp,-.8,.8)*.6+vec2(-.42,-.55),.62));vec3 mc2;
    if(View.w>.5){town3(p,6.,e,nt);vec3 rr1=reflect(-V,nt);float lit=max(dot(nt,ld),0.);vec3 base=vec3(.010,.011,.011)+vec3(.010,.020,.017)*fb(p*.02);vec3 F2=e.b>.90?vec3(.30,.74,.66):e.b>.71?vec3(.60,.72,.84):e.b>.52?vec3(1.,.80,.46):vec3(.70,.47,.29);mc2=e.b>.31?F2*(env(rr1,lp)*.8+.05)*(.25+1.0*lit*lit):e.b>.10?vec3(.030,.095,.068)*(.35+.9*lit):base*(.45+1.3*e.g*e.g)+env(rr1,lp)*.014;}
    else{vec2 w=mw(p);float zm=View.z/.0665;land3(w,zm,4.0,e,nt);vec3 rr1=reflect(-V,nt);float lit=max(dot(nt,ld),0.),h0=e.r;float rdw=length(w)/7230.;
     if(rdw>1.)mc2=vec3(.013,.013,.014)+env(rf,lp)*.05;
     else if(e.g>.75){float pol=clamp(smoothstep(.16,.66,h0)*(.12+1.45*lit*lit),0.,1.);vec3 pt2=mix(vec3(.030,.026,.022),vec3(.026,.052,.044),smoothstep(.35,.75,fb(w*.0012+3.))*(1.-pol))*(.25+.85*lit);mc2=mix(pt2+env(rr1,lp)*.022,F*(env(rr1,lp)*1.0+.04)*(.30+.95*lit),pol*.88);}
     else{float sh3=smoothstep(0.,.55,e.g);float v=fb(w*.0024+vec2(fb(w*.0011)*3.,0.));vec3 ma=mix(vec3(.008,.060,.062),vec3(.030,.200,.185),smoothstep(.3,.7,v))*(.55+.75*sh3)*(1.-.35*e.b);ma*=1.-.35*smoothstep(.46,.5,abs(fract(v*7.)-.5)*1.);mc2=ma+env(normalize(rf+vec3((v-.5)*.12,0.,0.)),lp)*.055;}
     mc2*=1.-.5*smoothstep(.95,1.,rdw)*step(rdw,1.);}
    mc2*=1.-.45*smoothstep(-22.,0.,bx(p,vec2(639.,540.),vec2(573.,474.),10.));col=mix(col,mc2,fm*(1.-hide));}}
  /* 镜面 */
  if(Page==0){float fc=1.-smoothstep(RF-1.,RF+.5,r);if(fc>0.){vec2 q=uv*vec2(-1.,1.)+vec2(1.,0.);q=(q-.5)*.82+vec2(.5,.47);vec3 w=lin(mirror(q));float wl=dot(w,vec3(.3,.6,.1));w=mix(vec3(wl),w,.34);w=pow(w,vec3(.72))*.80+.10;w*=vec3(.93,.99,1.05);
    float sw=(p.x-mc.x)*.80+(p.y-mc.y)*.60-(Light.x-960.)*.35;w+=vec3(1.,.98,.95)*(.20*exp(-pow((sw+150.)/70.,2.))+.10*exp(-pow((sw+20.)/22.,2.)));float sc=smoothstep(.93,1.,vn(vec2(dot(d,vec2(.6,-.8))*.9,dot(d,vec2(.8,.6))*.012)));w+=sc*.045;
    w*=mix(1.,.40,smoothstep(RF-150.,RF,r));w*=1.-.35*smoothstep(RF-40.,RF,length(d+vec2(-6.,-12.)));w*=1.-.38*exp(-pow(length((p-vec2(960.,868.))*vec2(1.,4.6))/150.,2.));col=mix(col,w,fc);}}
  else if(RO>500.&&!pl){vec3 gc=vec3(.36,.18,.05)*.5*exp(-r/70.);col+=gc;float rr=46.;if(r<rr*1.03){float q=r/rr;float z=sqrt(max(1.-q*q,0.));vec3 sn=vec3(d/rr,z);vec3 rr2=reflect(vec3(0.,0.,-1.),sn);col=mix(col,vec3(1.,.56,.17)*(env(rr2,lp*.8)*1.15+.12+.30*max(dot(sn,normalize(vec3(lp-vec2(.2,.4),1.))),0.)),1.-smoothstep(.98,1.02,q));}}
 }
 col=mix(bg,col,cov);
 /* 错金银：丝线与图标 */
 float an2=.5+.5*sin(p.x*.004-p.y*.003+lp.x*3.);vec3 tc=lin(t.rgb);float hb=dot(N.xy,normalize(vec2(-.6,-.8)));
 if(m.g>.002)col=mix(col,vec3(.93,.80,.56)*(.34+.42*an2),clamp(m.g,0.,1.));
 if(m.r>.002)col=mix(col,tc*(.70+.35*an2)*(1.+clamp(hb,-.7,.9)*1.0)+vec3(1.,.95,.85)*smoothstep(.25,.8,hb)*.22,clamp(m.r,0.,1.));
 col+=tc*m.b*1.2;
 fragColor=vec4(gam(aces(col*1.45))+(h1(gl_FragCoord.xy)-.5)/255.,1.);}
