// MNA (Norton form) + Newton-Raphson. No libc except libm.
extern "C" double exp(double); extern "C" double log(double);
static double A[256][257];
static double ab(double x){return x<0?-x:x;}
static void g(int a,int b,double G){A[a][a]+=G;A[b][b]+=G;A[a][b]-=G;A[b][a]-=G;}
// c: m rows {type(0 batt,1 res,2 led),a,b,value,rint}; out: m rows {V,I,P}. 0=ok
extern "C" int sim(int n,int m,const double*c,double*out){
 const double nvt=2*0.025852,RS=5,VF[6]={2.0,2.2,3.1,2.1,3.2,2.05};
 double V[256]={0},vd[200]={0},is[200],vc[200];
 int N=n;for(int k=0;k<m;k++)if(c[5*k]==2)N++;
 if(m>200||N>256)return 3;
 for(int k=0;k<m;k++)if(c[5*k]==2){is[k]=.02/(exp((VF[(int)c[5*k+3]]-.02*RS)/nvt)-1);vc[k]=nvt*log(nvt/(1.41421356*is[k]));}
 for(int it=0;it<500;it++){
  for(int i=0;i<N;i++)for(int j=0;j<=N;j++)A[i][j]=(i==j)?1e-10:0;
  for(int k=0,x=n;k<m;k++){const double*q=c+5*k;int t=q[0],a=q[1],b=q[2];
   if(t==0){double G=1/q[4];g(a,b,G);A[a][N]+=q[3]*G;A[b][N]-=q[3]*G;}
   else if(t==1)g(a,b,1/q[3]);
   else{double e=exp(vd[k]/nvt),G=is[k]*e/nvt,I=is[k]*(e-1)-G*vd[k];g(a,x,1/RS);g(x,b,G);A[x][N]-=I;A[b][N]+=I;x++;}}
  for(int j=0;j<=N;j++)A[0][j]=(j==0);
  for(int i=0;i<N;i++){int p=i;for(int r=i+1;r<N;r++)if(ab(A[r][i])>ab(A[p][i]))p=r;
   if(ab(A[p][i])<1e-30)return 1;
   for(int j=i;j<=N;j++){double t=A[i][j];A[i][j]=A[p][j];A[p][j]=t;}
   for(int r=i+1;r<N;r++){double f=A[r][i]/A[i][i];if(f!=0)for(int j=i;j<=N;j++)A[r][j]-=f*A[i][j];}}
  double d=0,nv[256];for(int i=N-1;i>=0;i--){double s=A[i][N];for(int j=i+1;j<N;j++)s-=A[i][j]*nv[j];nv[i]=s/A[i][i];}
  for(int i=0;i<N;i++)V[i]=nv[i];
  bool lim=false;
  for(int k=0,x=n;k<m;k++)if(c[5*k]==2){double v=V[x++]-V[(int)c[5*k+2]],o=vd[k];if(ab(v-o)>d)d=ab(v-o);
   if(v>vc[k]&&ab(v-o)>2*nvt){double z=1+(v-o)/nvt;v=o>0?(z>0?o+nvt*log(z):vc[k]):nvt*log(v/nvt);lim=true;}vd[k]=v;}
  if(!lim&&d<1e-9&&it>0){
   for(int k=0,x=n;k<m;k++){const double*q=c+5*k;int t=q[0];double v=V[(int)q[1]]-V[(int)q[2]],i;
    if(t==0)i=(q[3]-v)/q[4];else if(t==1)i=v/q[3];else i=(V[(int)q[1]]-V[x++])/RS;
    out[3*k]=v;out[3*k+1]=i;out[3*k+2]=v*i;}
   return 0;}
 }
 return 2;
}
#ifdef __ANDROID__
#include <jni.h>
extern "C" JNIEXPORT jint JNICALL Java_s_M_sim(JNIEnv*e,jclass,jint n,jint m,jdoubleArray c,jdoubleArray o){
 static double in[1000],out[600];if(m>200)return 3;
 e->GetDoubleArrayRegion(c,0,5*m,in);int r=sim(n,m,in,out);
 if(!r)e->SetDoubleArrayRegion(o,0,3*m,out);return r;}
#endif
