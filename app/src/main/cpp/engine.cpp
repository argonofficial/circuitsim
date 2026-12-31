// Modified nodal analysis, Newton-Raphson, TR-BDF2 transient. No libc except libm.
extern "C" double sqrt(double);
extern "C" double exp(double); extern "C" double log(double);
static double A[256][257], vd[200], vw[200];
static int nNodes;
static double ab(double x){return x<0?-x:x;}
static double pj(double v,double o,double u,double c,bool&l){
 if(v>c&&ab(v-o)>2*u){double z=1+(v-o)/u;l=true;return o>0?(z>0?o+u*log(z):c):u*log(v/u);}return v;}
// diode models 16 Zener, 17 bidirectional TVS, 18 constant-current: current i and slope y at junction voltage v
static void special(int d,double v,double&i,double&y){const double n=0.05,Ib=5e-3;
 if(d==16){double f=1e-14*exp(v/0.04),r=Ib*exp(-(v+5.1)/n);i=f-1e-14-r;y=f/0.04+r/n;}
 else if(d==17){double f=Ib*exp((v-6.8)/n),r=Ib*exp(-(v+6.8)/n);i=f-r;y=(f+r)/n;}
 else if(v>0){i=0.0104*v/(v+0.2);y=0.0104*0.2/((v+0.2)*(v+0.2));}
 else{double f=1e-9*exp(-v/0.05);i=1e-9-f+0.06*v*1e-6;y=f/0.05+6e-8;}}
// stray node capacitance, only switched on for retries: Gp = C/h, Vp = last accepted node voltages
static double Gp=0,Vp[256];
static int itMax=500;
// ---- linear layer: MNA matrix in A (last column = right side) ----
// every element is linearised into branches: current a->b = G1*(Vp1-Vq1) + G2*(Vp2-Vq2) + J
struct Br{int a,b,p,q,p2,q2;double G,G2,J;};
static Br br[640];static int nb;
static double R[256][257],W[256][257],T[640][641],Gs=0;  // Gs: shunt for DC gmin stepping
int engineForce=0;            // host tests only: 1 = Krylov, 2 = sparse tableau
int engineUsed[3];            // solves done by {LU, Krylov, tableau}
static void add(int a,int b,int p,int q,double G,double J,int p2=0,int q2=0,double G2=0){br[nb++]={a,b,p,q,p2,q2,G,G2,J};}
static bool lu(double M[][257],int N,double*x){
 for(int i=0;i<N;i++){int p=i;for(int r=i+1;r<N;r++)if(ab(M[r][i])>ab(M[p][i]))p=r;
  if(ab(M[p][i])<1e-30)return false;
  if(p!=i)for(int j=i;j<=N;j++){double t=M[i][j];M[i][j]=M[p][j];M[p][j]=t;}
  int col[257],nz=0;for(int j=i;j<=N;j++)if(M[i][j]!=0)col[nz++]=j;
  for(int r=i+1;r<N;r++){if(M[r][i]==0)continue;double f=M[r][i]/M[i][i];for(int h=0;h<nz;h++)M[r][col[h]]-=f*M[i][col[h]];}}
 for(int i=N-1;i>=0;i--){double t=M[i][N];for(int j=i+1;j<N;j++)if(M[i][j]!=0)t-=M[i][j]*x[j];x[i]=t/M[i][i];}
 return true;}
// backward error of x, row by row
static bool good(double M[][257],int N,const double*x){
 for(int i=0;i<N;i++){double r=-M[i][N],s=ab(M[i][N]);for(int j=0;j<N;j++){r+=M[i][j]*x[j];s+=ab(M[i][j]*x[j]);}
  if(!(ab(r)<=1e-10*s+1e-14))return false;}
 return true;}
// Krylov: BiCGSTAB preconditioned with ILU(0)
static bool krylov(double M[][257],int N,double*x){
 static double L[256][256];
 for(int i=0;i<N;i++)for(int j=0;j<N;j++)L[i][j]=M[i][j];
 for(int i=1;i<N;i++)for(int k=0;k<i;k++){if(L[i][k]==0)continue;if(ab(L[k][k])<1e-30)return false;
  L[i][k]/=L[k][k];for(int j=k+1;j<N;j++)if(L[i][j]!=0)L[i][j]-=L[i][k]*L[k][j];}
 for(int i=0;i<N;i++)if(ab(L[i][i])<1e-30)return false;
 auto pre=[&](const double*in,double*o){
  for(int i=0;i<N;i++){double t=in[i];for(int j=0;j<i;j++)t-=L[i][j]*o[j];o[i]=t;}
  for(int i=N-1;i>=0;i--){double t=o[i];for(int j=i+1;j<N;j++)t-=L[i][j]*o[j];o[i]=t/L[i][i];}};
 auto mul=[&](const double*in,double*o){for(int i=0;i<N;i++){double t=0;for(int j=0;j<N;j++)t+=M[i][j]*in[j];o[i]=t;}};
 auto dot=[&](const double*a,const double*b){double t=0;for(int i=0;i<N;i++)t+=a[i]*b[i];return t;};
 double r[256],r0[256],p[256],v[256],y[256],z[256],t[256],q[256];
 double b[256];for(int i=0;i<N;i++)b[i]=M[i][N];
 pre(b,x);mul(x,r);for(int i=0;i<N;i++){r[i]=b[i]-r[i];r0[i]=r[i];p[i]=v[i]=0;}
 double rho=1,al=1,om=1;
 for(int it=0;it<40;it++){
  if(good(M,N,x))return true;
  double rn=dot(r0,r);if(rn==0||om==0)break;
  double be=(rn/rho)*(al/om);rho=rn;for(int i=0;i<N;i++)p[i]=r[i]+be*(p[i]-om*v[i]);
  pre(p,y);mul(y,v);double d=dot(r0,v);if(d==0)break;al=rho/d;
  for(int i=0;i<N;i++){x[i]+=al*y[i];q[i]=r[i]-al*v[i];}
  pre(q,z);mul(z,t);double tt=dot(t,t);om=tt>0?dot(t,q)/tt:0;
  for(int i=0;i<N;i++){x[i]+=om*z[i];r[i]=q[i]-om*t[i];}}
 return good(M,N,x);}
// Order reduction: exact Kron (Schur) elimination of simple nodes, then Krylov or LU on what is left
static bool reduced(int N,double*X){
 static int gone[256],keep[256];static bool off[256];
 for(int i=0;i<N;i++){off[i]=false;for(int j=0;j<=N;j++)R[i][j]=A[i][j];}
 int ng=0;
 for(int i=1;i<N;i++){int deg=0;double col=0;
  for(int j=0;j<N;j++)if(j!=i&&!off[j]&&(R[i][j]!=0||R[j][i]!=0)){deg++;if(ab(R[j][i])>col)col=ab(R[j][i]);}
  if(deg>2||ab(R[i][i])<col||ab(R[i][i])<1e-9)continue;
  off[i]=true;gone[ng++]=i;
  for(int r=0;r<N;r++){if(off[r]||R[r][i]==0)continue;double f=R[r][i]/R[i][i];
   for(int j=0;j<=N;j++)if(j==N||!off[j])R[r][j]-=f*R[i][j];R[r][i]=0;}}
 int nk=0;for(int i=0;i<N;i++)if(!off[i])keep[nk++]=i;
 for(int i=0;i<nk;i++){for(int j=0;j<nk;j++)W[i][j]=R[keep[i]][keep[j]];W[i][nk]=R[keep[i]][N];}
 double y[256];int how=0;
 if((engineForce==1||nk>=120)&&krylov(W,nk,y))how=1;
 else{if(!lu(W,nk,y))return false;}
 engineUsed[how]++;
 for(int i=0;i<N;i++)X[i]=0;
 for(int i=0;i<nk;i++)X[keep[i]]=y[i];
 bool before[256]={0};for(int h=0;h<ng;h++)before[gone[h]]=true;
 for(int g=ng-1;g>=0;g--){int i=gone[g];before[i]=false;double t=R[i][N];
  // columns eliminated before i are no longer part of row i
  for(int j=0;j<N;j++)if(j!=i&&!before[j])t-=R[i][j]*X[j];
  X[i]=t/R[i][i];}
 return good(A,N,X);}
// Sparse tableau: unknowns node voltages, branch currents and branch voltages. Used when nodal form fails
static bool tableau(int N,double gmin,double*X){
 int S=N+2*nb;if(S>640)return false;
 int I=N,U=N+nb;
 for(int i=0;i<S;i++)for(int j=0;j<=S;j++)T[i][j]=0;
 for(int i=1;i<N;i++){double gp=i<nNodes?Gp:0;T[i][i]=gmin+Gs+gp;T[i][S]=gp*Vp[i];}
 T[0][0]=1;
 for(int k=0;k<nb;k++){const Br&e=br[k];
  if(e.a)T[e.a][I+k]+=1;if(e.b)T[e.b][I+k]-=1;                 // KCL
  double*v=T[N+k];v[U+k]=1;v[e.a]-=1;v[e.b]+=1;                // KVL
  double*c=T[U+k];
  if(e.G2==0&&e.p==e.a&&e.q==e.b&&e.G>1){c[U+k]=1;c[I+k]=-1/e.G;c[S]=-e.J/e.G;}  // resistance form
  else{c[I+k]=1;c[S]=e.J;c[e.p]-=e.G;c[e.q]+=e.G;c[e.p2]-=e.G2;c[e.q2]+=e.G2;}}
 static int col[641];
 for(int i=0;i<S;i++){int p=i;for(int r=i+1;r<S;r++)if(ab(T[r][i])>ab(T[p][i]))p=r;
  if(ab(T[p][i])<1e-30)return false;
  if(p!=i)for(int j=i;j<=S;j++){double t=T[i][j];T[i][j]=T[p][j];T[p][j]=t;}
  int nz=0;for(int j=i;j<=S;j++)if(T[i][j]!=0)col[nz++]=j;      // sparse row update
  for(int r=i+1;r<S;r++){if(T[r][i]==0)continue;double f=T[r][i]/T[i][i];for(int h=0;h<nz;h++)T[r][col[h]]-=f*T[i][col[h]];}}
 static double x[640];
 for(int i=S-1;i>=0;i--){double t=T[i][S];for(int j=i+1;j<S;j++)if(T[i][j]!=0)t-=T[i][j]*x[j];x[i]=t/T[i][i];}
 for(int i=0;i<N;i++)X[i]=x[i];
 engineUsed[2]++;return true;}
// modified nodal analysis first, tableau as the second formulation
static bool linear(int N,double*X){
 for(int i=0;i<N;i++)for(int j=0;j<=N;j++)A[i][j]=(i==j)?1e-12+Gs:0;
 for(int k=0;k<nb;k++){const Br&e=br[k];
  double G[2]={e.G,e.G2};int p[2]={e.p,e.p2},q[2]={e.q,e.q2};
  for(int h=0;h<2;h++){A[e.a][p[h]]+=G[h];A[e.a][q[h]]-=G[h];A[e.b][p[h]]-=G[h];A[e.b][q[h]]+=G[h];}
  A[e.a][N]-=e.J;A[e.b][N]+=e.J;}
 if(Gp>0)for(int i=1;i<N&&i<256;i++)if(i<nNodes){A[i][i]+=Gp;A[i][N]+=Gp*Vp[i];}
 for(int j=0;j<=N;j++)A[0][j]=(j==0);
 if(engineForce!=2&&reduced(N,X))return true;
 return tableau(N,1e-12,X);}
// type 7 BJT: a=collector b=base col4=emitter value=beta (negative: PNP). Ebers-Moll
static void bjt(const double*q,double vbe,double vbc){const double T=0.025852,Is=1e-14,rv=2;
 int c=q[1],b=q[2],e=q[4];double s=q[3]<0?-1:1,bf=ab(q[3]),x=exp(vbe/T),y=exp(vbc/T),f=Is*(x-1),r=Is*(y-1),gf=Is*x/T,gr=Is*y/T;
 add(c,e,b,e,gf,s*(f-r-gf*vbe+gr*vbc),b,c,-gr);
 add(b,e,b,e,gf/bf,s*(f-gf*vbe)/bf);
 add(b,c,b,c,gr/rv,s*(r-gr*vbc)/rv);}
// type 8 MOSFET, square law: a=drain b=gate col4=source value=threshold (negative: P-channel)
static void idsat(double vgs,double vds,double vt,double&i,double&gm,double&gd){const double k=0.1,l=0.01;
 double o=vgs-vt;if(o<=0){i=gm=gd=0;return;}double c=1+l*vds;
 if(vds<o){i=k*(o-vds/2)*vds*c;gm=k*vds*c;gd=k*(o-vds)*c+k*(o-vds/2)*vds*l;}
 else{i=k*o*o/2*c;gm=k*o*c;gd=k*o*o/2*l;}}
static double mosfet(double vt,double vgs,double vds,double&gm,double&gd){double i;
 if(vds>=0){idsat(vgs,vds,vt,i,gm,gd);return i;}
 double a,b;idsat(vgs-vds,-vds,vt,i,a,b);gm=-a;gd=a+b;return -i;}
// type 9 filament lamp, 1 W at its rated voltage: resistance rises tenfold from cold to hot
static double lamp(double vr,double v,double&y){double g0=10/(vr*vr),u=sqrt(ab(v)/vr),d=1+9*u;y=g0*(1+4.5*u)/(d*d);return g0*v/d;}
static int solve(int n,int m,const double*c,const double*G,const double*J,double*out){
 double V[256]={0},X[256],is[200],nv[200],rs[200],vc[200];
 const double VT=0.025852,VF[16]={2.0,2.2,3.1,2.1,3.2,2.05,1.3,3.4,3.0,2.02,1.9,3.0,2.4,3.05,3.15,3.12};
 const double DM[19][3]={{2.52e-9,1.752,.568},{14.1e-9,1.984,.034},{7e-9,1.8,.034},{63e-9,1.7,.014},{3e-6,1.1,.04},{2e-5,1.05,.03},{2e-7,1.05,2},{2e-7,1.3,7},{1e-7,1.1,3},{5e-10,1.7,.05},{7e-9,1.8,.035},{50e-9,1.7,.015},{2e-5,1.05,.035},{3e-7,1.1,4},{3e-7,1.4,10},{6e-10,1.7,.04},{1e-14,1.5,1},{1e-14,2,.5},{1e-9,2,1}};
 int N=n,nj=0,nq=0;for(int k=0;k<m;k++)nq+=c[5*k]==7||c[5*k]==8||c[5*k]==9;
 for(int k=0;k<m;k++){int t=c[5*k];if(t!=2&&t!=5)continue;
  int d=t==5?(int)c[5*k+3]:0;nv[k]=(t==2?2:DM[d][1])*VT;rs[k]=t==2?5:DM[d][2];is[k]=t==2?.02/(exp((VF[(int)c[5*k+3]]-.1)/nv[k])-1):DM[d][0];
  vc[k]=nv[k]*log(nv[k]/(1.41421356*is[k]));N++;nj++;}
 if(N>256)return 3;
 nNodes=n;
 for(int it=0;it<itMax;it++){
  nb=0;
  for(int k=0,x=n;k<m;k++){const double*q=c+5*k;int t=q[0],a=q[1],b=q[2];
   if(t==0){double Y=1/q[4];add(a,b,a,b,Y,-q[3]*Y);}
   else if(t==1)add(a,b,a,b,1/q[3],0);
   else if(t==3||t==6)add(a,b,a,b,G[k],J[k]);
   else if(t==4){if((int)q[3]&1)add(a,b,a,b,1/(q[4]>0?q[4]:1e-3),0);}
   else if(t==7)bjt(q,vd[k],vw[k]);
   else if(t==8){int src=q[4];double p=q[3]<0?-1:1,gm,gd,i=mosfet(ab(q[3]),vd[k],vw[k],gm,gd);add(a,src,b,src,gm,p*(i-gm*vd[k]-gd*vw[k]),a,src,gd);}
   else if(t==9){double y,i=lamp(q[3],vd[k],y);add(a,b,a,b,y,i-y*vd[k]);}
   else{double Y,I;if(t==5&&q[3]>=16){special(q[3],vd[k],I,Y);I-=Y*vd[k];}else{double e=exp(vd[k]/nv[k]);Y=is[k]*e/nv[k];I=is[k]*(e-1)-Y*vd[k];}add(a,x,a,x,1/rs[k],0);add(x,b,x,b,Y,I);x++;}}
  if(!linear(N,X))return 1;
  for(int i=0;i<N;i++)V[i]=X[i];
  double d=0;bool lim=false;
  for(int k=0,x=n;k<m;k++){int t=c[5*k];if(t==7){int C=c[5*k+1],B=c[5*k+2],Em=c[5*k+4];double s=c[5*k+3]<0?-1:1,T=0.025852,cr=T*log(T/1.41421356e-14);
    double u=s*(V[B]-V[Em]),w=s*(V[B]-V[C]);if(ab(u-vd[k])>d)d=ab(u-vd[k]);if(ab(w-vw[k])>d)d=ab(w-vw[k]);
    vd[k]=pj(u,vd[k],T,cr,lim);vw[k]=pj(w,vw[k],T,cr,lim);continue;}
   if(t==8){int D=c[5*k+1],Gt=c[5*k+2],S=c[5*k+4];double p=c[5*k+3]<0?-1:1,u=p*(V[Gt]-V[S]),w=p*(V[D]-V[S]);
    if(ab(u-vd[k])>d)d=ab(u-vd[k]);if(ab(w-vw[k])>d)d=ab(w-vw[k]);
    if(ab(u-vd[k])>1){u=vd[k]+(u>vd[k]?1:-1);lim=true;}if(ab(w-vw[k])>2){w=vw[k]+(w>vw[k]?2:-2);lim=true;}vd[k]=u;vw[k]=w;continue;}
   if(t==9){double v=V[(int)c[5*k+1]]-V[(int)c[5*k+2]];if(ab(v-vd[k])>d)d=ab(v-vd[k]);vd[k]=v;continue;}
   if(t!=2&&t!=5)continue;
   double v=V[x++]-V[(int)c[5*k+2]],o=vd[k],u=nv[k];if(ab(v-o)>d)d=ab(v-o);
   if((int)c[5*k]==5&&c[5*k+3]>=16){if(ab(v-o)>.1){v=o+(v>o?.1:-.1);lim=true;}}
   else if(v>vc[k]&&ab(v-o)>2*u){double z=1+(v-o)/u;v=o>0?(z>0?o+u*log(z):vc[k]):u*log(v/u);lim=true;}vd[k]=v;}
  if((!nj&&!nq)||(!lim&&d<1e-9&&it>0)){
   for(int k=0,x=n;k<m;k++){const double*q=c+5*k;int t=q[0],a=q[1];double v=V[a]-V[(int)q[2]],i;
    double y;if(t==9)i=lamp(q[3],v,y);else if(t==0)i=(q[3]-v)/q[4];else if(t==1)i=v/q[3];else if(t==3||t==6)i=G[k]*v+J[k];else if(t==4)i=((int)q[3]&1)?v/(q[4]>0?q[4]:1e-3):0;else i=(V[a]-V[x++])/rs[k];
    if(t==7){int e=q[4];double s=q[3]<0?-1:1,f=1e-14*(exp(vd[k]/0.025852)-1),r=1e-14*(exp(vw[k]/0.025852)-1),ic=s*(f-1.5*r),ib=s*(f/ab(q[3])+r/2);
     v=V[a]-V[e];out[3*k]=v;out[3*k+1]=ic;out[3*k+2]=v*ic+(V[(int)q[2]]-V[e])*ib;continue;}
    if(t==8){int src=q[4];double p=q[3]<0?-1:1,gm,gd;v=V[a]-V[src];i=p*mosfet(ab(q[3]),p*(V[(int)q[2]]-V[src]),p*v,gm,gd);}
    out[3*k]=v;out[3*k+1]=i;out[3*k+2]=v*i;}
   for(int i=0;i<n;i++)Vp[i]=V[i];
   return 0;}
 }
 return 2;
}
static double GG[200],JJ[200];
// ---- domain decomposition ----
// Parts that share no node except ground cannot affect each other. Each such island is its own
// small system, and in a transient integrates its whole window with its own step (waveform
// relaxation with exact partitions: one sweep converges).
static double C2[1000],S2[400],O2[600],VD[200],VW[200],VP[1024];
static int ord[200],first[201],nn[200],ni;
static int find(int*p,int i){while(p[i]!=i)i=p[i]=p[p[i]];return i;}
static void split(int n,int m,const double*c){
 static int p[256],root[200],loc[256];
 for(int i=0;i<n;i++)p[i]=i;
 for(int k=0;k<m;k++){const double*q=c+5*k;int a=q[1],b=q[2],e=q[0]==7||q[0]==8?(int)q[4]:0,x=0;
  int t[3]={a,b,e};for(int h=0;h<3;h++)if(t[h]){if(x)p[find(p,t[h])]=find(p,x);else x=t[h];}}
 for(int k=0;k<m;k++){const double*q=c+5*k;int a=q[1],b=q[2],e=q[0]==7||q[0]==8?(int)q[4]:0,x=a?a:b?b:e;root[k]=x?find(p,x):0;}
 static bool done[200];for(int k=0;k<m;k++)done[k]=false;
 ni=0;int at=0;
 for(int k=0;k<m;k++){if(done[k])continue;first[ni]=at;
  for(int i=0;i<n;i++)loc[i]=-1;loc[0]=0;int used=1;
  for(int j=k;j<m;j++){if(done[j]||root[j]!=root[k])continue;done[j]=true;ord[at]=j;
   double*d=C2+5*at;for(int h=0;h<5;h++)d[h]=c[5*j+h];
   int cols[3]={1,2,4};for(int h=0;h<(d[0]==7||d[0]==8?3:2);h++){int v=d[cols[h]];if(loc[v]<0)loc[v]=used++;d[cols[h]]=loc[v];}
   at++;}
  nn[ni++]=used;}
 first[ni]=at;}
// DC, with gmin stepping when Newton does not converge from zero
static int dc(int n,int m,const double*c,const double*G,const double*J,double*out){
 int r=solve(n,m,c,G,J,out);if(r!=2)return r;
 for(int k=0;k<m;k++)vd[k]=vw[k]=0;
 for(double g=1e-2;g>1e-10;g/=10){Gs=g;r=solve(n,m,c,G,J,out);if(r){Gs=0;return r;}}
 Gs=0;return solve(n,m,c,G,J,out);}
// DC: capacitor open, inductor 1 mOhm
extern "C" int sim(int n,int m,const double*c,double*out){
 if(m>200||n>256)return 3;
 split(n,m,c);
 for(int i=0;i<ni;i++){int f=first[i],len=first[i+1]-f;
  for(int k=0;k<len;k++){GG[k]=C2[5*(f+k)]==6?1000:0;JJ[k]=0;vd[k]=vw[k]=0;}
  int r=dc(nn[i],len,C2+5*f,GG,JJ,O2+3*f);if(r)return r;}
 for(int k=0;k<m;k++)for(int h=0;h<3;h++)out[3*ord[k]+h]=O2[3*k+h];
 return 0;}
// one TR-BDF2 step of length h (backward Euler if be)
static int step(int n,int m,const double*c,double*s,double*out,double h,bool be){
 const double y=0.5857864376269049,z=(1-y)*(1-y),w=y*(2-y);
 for(int k=0;k<m;k++){int t=c[5*k];double val=c[5*k+3],v=s[2*k],i=s[2*k+1];
  if(t==3){GG[k]=(be?1:2/y)*val/h;JJ[k]=-(GG[k]*v+(be?0:i));}
  if(t==6){GG[k]=(be?1:y/2)*h/val;JJ[k]=i+(be?0:GG[k]*v);}}
 int r=solve(n,m,c,GG,JJ,out);if(r)return r;
 if(!be){for(int k=0;k<m;k++){int t=c[5*k];
    if(t==3)JJ[k]=-GG[k]*(out[3*k]-z*s[2*k])/w;
    if(t==6)JJ[k]=(out[3*k+1]-z*s[2*k+1])/w;}
  r=solve(n,m,c,GG,JJ,out);if(r)return r;}
 for(int k=0;k<m;k++){s[2*k]=out[3*k];s[2*k+1]=out[3*k+1];}
 return 0;}
// A circuit that flips (multivibrator) may not converge at the frame's step: retry as two halves
static int advance(int n,int m,const double*c,double*s,double*out,double h,bool be,int depth){
 double d0[200],w0[200];for(int k=0;k<m;k++){d0[k]=vd[k];w0[k]=vw[k];}
 Gp=depth?1e-8/h:0;
 itMax=depth<14?60:500;
 int r=step(n,m,c,s,out,h,be);
 itMax=500;
 Gp=0;
 if(r!=2||depth>=14)return r;
 for(int k=0;k<m;k++){vd[k]=d0[k];vw[k]=w0[k];}
 r=advance(n,m,c,s,out,h/2,be,depth+1);if(r)return r;
 return advance(n,m,c,s,out,h/2,false,depth+1);}
// s: m rows {v,i}. restart: first step is backward Euler (i of C, v of L unknown)
extern "C" int tran(int n,int m,const double*c,double*s,double*out,double h,int steps,int restart){
 if(m>200||n>256)return 3;
 split(n,m,c);
 if(restart){for(int k=0;k<200;k++)VD[k]=VW[k]=0;for(int i=0;i<1024;i++)VP[i]=0;}
 for(int k=0;k<m;k++){S2[2*k]=s[2*ord[k]];S2[2*k+1]=s[2*ord[k]+1];}
 int off=0;
 for(int i=0;i<ni;i++){int f=first[i],len=first[i+1]-f;
  for(int k=0;k<len;k++){vd[k]=VD[f+k];vw[k]=VW[f+k];}
  for(int v=0;v<nn[i];v++)Vp[v]=VP[off+v];
  for(int t=0;t<steps;t++){int r=advance(nn[i],len,C2+5*f,S2+2*f,O2+3*f,h,restart&&t==0,0);if(r)return r;}
  for(int k=0;k<len;k++){VD[f+k]=vd[k];VW[f+k]=vw[k];}
  for(int v=0;v<nn[i];v++)VP[off+v]=Vp[v];
  off+=nn[i];}
 for(int k=0;k<m;k++){int j=ord[k];s[2*j]=S2[2*k];s[2*j+1]=S2[2*k+1];for(int h2=0;h2<3;h2++)out[3*j+h2]=O2[3*k+h2];}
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
