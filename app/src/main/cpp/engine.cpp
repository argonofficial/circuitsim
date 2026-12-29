// Nodal analysis, Newton-Raphson, TR-BDF2 transient. No libc except libm.
extern "C" double exp(double); extern "C" double log(double);
static double A[256][257], vd[200], vw[200];
static double ab(double x){return x<0?-x:x;}
static void g(int a,int b,double G){A[a][a]+=G;A[b][b]+=G;A[a][b]-=G;A[b][a]-=G;}
// types: 0 battery(V,col4=Rint) 1 res 2 LED 3 cap 4 switch 5 1N4148 6 inductor. reactive: i=G*v+J
static double pj(double v,double o,double u,double c,bool&l){
 if(v>c&&ab(v-o)>2*u){double z=1+(v-o)/u;l=true;return o>0?(z>0?o+u*log(z):c):u*log(v/u);}return v;}
// diode models 16 Zener, 17 bidirectional TVS, 18 constant-current: current i and slope y at junction voltage v
static void special(int d,double v,double&i,double&y){const double n=0.05,Ib=5e-3;
 if(d==16){double f=1e-14*exp(v/0.04),r=Ib*exp(-(v+5.1)/n);i=f-1e-14-r;y=f/0.04+r/n;}
 else if(d==17){double f=Ib*exp((v-6.8)/n),r=Ib*exp(-(v+6.8)/n);i=f-r;y=(f+r)/n;}
 else if(v>0){i=0.0104*v/(v+0.2);y=0.0104*0.2/((v+0.2)*(v+0.2));}
 else{double f=1e-9*exp(-v/0.05);i=1e-9-f+0.06*v*1e-6;y=f/0.05+6e-8;}}
// type 7 BJT: a=collector b=base col4=emitter value=beta (negative: PNP). Ebers-Moll
static void bjt(const double*q,int k,int N){const double T=0.025852,Is=1e-14,br=2;
 int c=q[1],b=q[2],e=q[4];double s=q[3]<0?-1:1,bf=ab(q[3]),x=exp(vd[k]/T),y=exp(vw[k]/T),f=Is*(x-1),r=Is*(y-1),gf=Is*x/T,gr=Is*y/T;
 double P[2]={gf,gf/bf},Q[2]={-(1+1/br)*gr,gr/br},I[2]={f-(1+1/br)*r,f/bf+r/br};int row[2]={c,b};
 for(int i=0;i<2;i++){double j=s*(I[i]-P[i]*vd[k]-Q[i]*vw[k]);int ns[2]={row[i],e};
  for(int h=0;h<2;h++){double m=h?-1:1;int n=ns[h];A[n][b]+=m*(P[i]+Q[i]);A[n][e]-=m*P[i];A[n][c]-=m*Q[i];A[n][N]-=m*j;}}}
static int solve(int n,int m,const double*c,const double*G,const double*J,double*out){
 double V[256]={0},X[256],is[200],nv[200],rs[200],vc[200];
 const double VT=0.025852,VF[16]={2.0,2.2,3.1,2.1,3.2,2.05,1.3,3.4,3.0,2.02,1.9,3.0,2.4,3.05,3.15,3.12};
 const double DM[19][3]={{2.52e-9,1.752,.568},{14.1e-9,1.984,.034},{7e-9,1.8,.034},{63e-9,1.7,.014},{3e-6,1.1,.04},{2e-5,1.05,.03},{2e-7,1.05,2},{2e-7,1.3,7},{1e-7,1.1,3},{5e-10,1.7,.05},{7e-9,1.8,.035},{50e-9,1.7,.015},{2e-5,1.05,.035},{3e-7,1.1,4},{3e-7,1.4,10},{6e-10,1.7,.04},{1e-14,1.5,1},{1e-14,2,.5},{1e-9,2,1}};
 int N=n,nj=0,nq=0;for(int k=0;k<m;k++)nq+=c[5*k]==7;
 for(int k=0;k<m;k++){int t=c[5*k];if(t!=2&&t!=5)continue;
  int d=t==5?(int)c[5*k+3]:0;nv[k]=(t==2?2:DM[d][1])*VT;rs[k]=t==2?5:DM[d][2];is[k]=t==2?.02/(exp((VF[(int)c[5*k+3]]-.1)/nv[k])-1):DM[d][0];
  vc[k]=nv[k]*log(nv[k]/(1.41421356*is[k]));N++;nj++;}
 if(N>256)return 3;
 for(int it=0;it<500;it++){
  for(int i=0;i<N;i++)for(int j=0;j<=N;j++)A[i][j]=(i==j)?1e-12:0;
  for(int k=0,x=n;k<m;k++){const double*q=c+5*k;int t=q[0],a=q[1],b=q[2];
   if(t==0){double Y=1/q[4];g(a,b,Y);A[a][N]+=q[3]*Y;A[b][N]-=q[3]*Y;}
   else if(t==1)g(a,b,1/q[3]);
   else if(t==3||t==6){g(a,b,G[k]);A[a][N]-=J[k];A[b][N]+=J[k];}
   else if(t==4){if((int)q[3]&1)g(a,b,1/(q[4]>0?q[4]:1e-3));}
   else if(t==7)bjt(q,k,N);
   else{double Y,I;if(t==5&&q[3]>=16){special(q[3],vd[k],I,Y);I-=Y*vd[k];}else{double e=exp(vd[k]/nv[k]);Y=is[k]*e/nv[k];I=is[k]*(e-1)-Y*vd[k];}g(a,x,1/rs[k]);g(x,b,Y);A[x][N]-=I;A[b][N]+=I;x++;}}
  for(int j=0;j<=N;j++)A[0][j]=(j==0);
  for(int i=0;i<N;i++){int p=i;for(int r=i+1;r<N;r++)if(ab(A[r][i])>ab(A[p][i]))p=r;
   if(ab(A[p][i])<1e-30)return 1;
   if(p!=i)for(int j=i;j<=N;j++){double t=A[i][j];A[i][j]=A[p][j];A[p][j]=t;}
   for(int r=i+1;r<N;r++){double f=A[r][i]/A[i][i];if(f!=0)for(int j=i;j<=N;j++)A[r][j]-=f*A[i][j];}}
  for(int i=N-1;i>=0;i--){double s=A[i][N];for(int j=i+1;j<N;j++)s-=A[i][j]*X[j];X[i]=s/A[i][i];}
  for(int i=0;i<N;i++)V[i]=X[i];
  double d=0;bool lim=false;
  for(int k=0,x=n;k<m;k++){int t=c[5*k];if(t==7){int C=c[5*k+1],B=c[5*k+2],Em=c[5*k+4];double s=c[5*k+3]<0?-1:1,T=0.025852,cr=T*log(T/1.41421356e-14);
    double u=s*(V[B]-V[Em]),w=s*(V[B]-V[C]);if(ab(u-vd[k])>d)d=ab(u-vd[k]);if(ab(w-vw[k])>d)d=ab(w-vw[k]);
    vd[k]=pj(u,vd[k],T,cr,lim);vw[k]=pj(w,vw[k],T,cr,lim);continue;}
   if(t!=2&&t!=5)continue;
   double v=V[x++]-V[(int)c[5*k+2]],o=vd[k],u=nv[k];if(ab(v-o)>d)d=ab(v-o);
   if((int)c[5*k]==5&&c[5*k+3]>=16){if(ab(v-o)>.1){v=o+(v>o?.1:-.1);lim=true;}}
   else if(v>vc[k]&&ab(v-o)>2*u){double z=1+(v-o)/u;v=o>0?(z>0?o+u*log(z):vc[k]):u*log(v/u);lim=true;}vd[k]=v;}
  if((!nj&&!nq)||(!lim&&d<1e-9&&it>0)){
   for(int k=0,x=n;k<m;k++){const double*q=c+5*k;int t=q[0],a=q[1];double v=V[a]-V[(int)q[2]],i;
    if(t==0)i=(q[3]-v)/q[4];else if(t==1)i=v/q[3];else if(t==3||t==6)i=G[k]*v+J[k];else if(t==4)i=((int)q[3]&1)?v/(q[4]>0?q[4]:1e-3):0;else i=(V[a]-V[x++])/rs[k];
    if(t==7){int e=q[4];double s=q[3]<0?-1:1,f=1e-14*(exp(vd[k]/0.025852)-1),r=1e-14*(exp(vw[k]/0.025852)-1),ic=s*(f-1.5*r),ib=s*(f/ab(q[3])+r/2);
     v=V[a]-V[e];out[3*k]=v;out[3*k+1]=ic;out[3*k+2]=v*ic+(V[(int)q[2]]-V[e])*ib;continue;}
    out[3*k]=v;out[3*k+1]=i;out[3*k+2]=v*i;}
   return 0;}
 }
 return 2;
}
static double GG[200],JJ[200];
// DC: capacitor open, inductor 1 mOhm
extern "C" int sim(int n,int m,const double*c,double*out){
 if(m>200)return 3;
 for(int k=0;k<m;k++){GG[k]=c[5*k]==6?1000:0;JJ[k]=0;vd[k]=vw[k]=0;}
 return solve(n,m,c,GG,JJ,out);}
// s: m rows {v,i}. restart: first step is backward Euler (i of C, v of L unknown)
extern "C" int tran(int n,int m,const double*c,double*s,double*out,double h,int steps,int restart){
 if(m>200)return 3;
 const double y=0.5857864376269049,z=(1-y)*(1-y),w=y*(2-y);
 if(restart)for(int k=0;k<m;k++)vd[k]=vw[k]=0;
 for(int n_=0;n_<steps;n_++){bool be=restart&&n_==0;
  for(int k=0;k<m;k++){int t=c[5*k];double val=c[5*k+3],v=s[2*k],i=s[2*k+1];
   if(t==3){GG[k]=(be?1:2/y)*val/h;JJ[k]=-(GG[k]*v+(be?0:i));}
   if(t==6){GG[k]=(be?1:y/2)*h/val;JJ[k]=i+(be?0:GG[k]*v);}}
  int r=solve(n,m,c,GG,JJ,out);if(r)return r;
  if(!be){for(int k=0;k<m;k++){int t=c[5*k];
     if(t==3)JJ[k]=-GG[k]*(out[3*k]-z*s[2*k])/w;
     if(t==6)JJ[k]=(out[3*k+1]-z*s[2*k+1])/w;}
   r=solve(n,m,c,GG,JJ,out);if(r)return r;}
  for(int k=0;k<m;k++){s[2*k]=out[3*k];s[2*k+1]=out[3*k+1];}}
 return 0;}
#ifdef __ANDROID__
#include <jni.h>
static double in[1000],res[600],st[400];
extern "C" JNIEXPORT jint JNICALL Java_s_M_sim(JNIEnv*e,jclass,jint n,jint m,jdoubleArray c,jdoubleArray o){
 if(m>200)return 3;e->GetDoubleArrayRegion(c,0,5*m,in);int r=sim(n,m,in,res);
 if(!r)e->SetDoubleArrayRegion(o,0,3*m,res);return r;}
extern "C" JNIEXPORT jint JNICALL Java_s_M_tran(JNIEnv*e,jclass,jint n,jint m,jdoubleArray c,jdoubleArray s,jdoubleArray o,jdouble h,jint steps,jint restart){
 if(m>200)return 3;e->GetDoubleArrayRegion(c,0,5*m,in);e->GetDoubleArrayRegion(s,0,2*m,st);
 int r=tran(n,m,in,st,res,h,steps,restart);
 if(!r){e->SetDoubleArrayRegion(o,0,3*m,res);e->SetDoubleArrayRegion(s,0,2*m,st);}return r;}
#endif
