#include <cstdio>
#include <cmath>
#include <ctime>
extern "C" int sim(int,int,const double*,double*);
extern "C" int tran(int,int,const double*,double*,double*,double,int,int);
void chk(const char*s,double got,double want){double e=fabs(got-want)/fabs(want);printf("%s got %.9g want %.9g err %.1e %s\n",s,got,want,e,e<1e-6?"PASS":"FAIL");}
extern int engineForce;
int main(){double o[30];
 {double c[]={0,1,0,9,.5, 1,1,0,1000,0};sim(2,2,c,o);chk("single R",o[4],9/1000.5);chk("power",9*o[1]-o[1]*o[1]*.5,o[5]);}
 {double c[]={0,1,0,9,.5, 1,1,2,100,0, 1,2,0,220,0};sim(3,3,c,o);chk("series",o[4],9/320.5);chk("KVL",o[3]+o[6],o[0]);}
 {double c[]={0,1,0,9,.5, 1,1,0,100,0, 1,1,0,200,0};sim(2,3,c,o);double r=200./3;chk("parallel",o[0],9*r/(r+.5));chk("KCL",o[4]+o[7],o[1]);}
 {double c[]={0,1,0,5,.5, 1,1,2,330,0, 2,2,0,0,0};sim(3,3,c,o);
  double nv=2*.025852,is=.02/(exp(1.9/nv)-1),lo=0,hi=50;for(int i=0;i<200;i++){double I=(lo+hi)/2/1000,v=nv*log(I/is+1)+I*335.5;if(v>5)hi=I*1000;else lo=I*1000;}
  chk("red LED",o[7],lo/1000);}
 {double c[]={0,1,0,9,.5, 2,0,1,0,0};sim(2,2,c,o);printf("reverse LED I=%.2e\n",o[4]);}
 {double c[]={0,0,0,9,.5};sim(1,1,c,o);chk("short",o[1],18);}
 {double c[]={0,1,0,9,.5, 0,2,0,5,.5, 1,1,2,100,0};sim(3,3,c,o);chk("two sources",o[7],4./101);}
 {double c[]={0,1,2,9,.5, 1,1,3,330,0, 2,3,2,0,0};int r=sim(4,3,c,o);printf("floating LED island r=%d I=%.6f %s\n",r,o[7],!r&&fabs(o[7]-.0204)<.002?"PASS":"FAIL");}
 {double c[]={0,1,0,9,.5, 2,1,2,0,0, 2,2,0,0,0};sim(3,3,c,o);printf("2 series LEDs over-current I=%.3f\n",o[4]);chk("series KVL",o[3]+o[6],o[0]);}
 {double c[]={0,1,0,9,.5, 4,1,2,0,0, 1,2,0,100,0};sim(3,3,c,o);printf("switch open I=%.1e %s\n",o[7],fabs(o[7])<1e-7?"PASS":"FAIL");c[8]=1;sim(3,3,c,o);chk("switch closed",o[7],9/100.501);}
 {static double c[600],out[360];double b[]={0,1,0,9,.5};for(int i=0;i<5;i++)c[i]=b[i];for(int k=0;k<40;k++){double*q=c+5+10*k;q[0]=1;q[1]=1;q[2]=k+2;q[3]=330;q[5]=2;q[6]=k+2;}
  clock_t t=clock();int r=0;for(int i=0;i<20;i++)r|=sim(42,81,c,out);printf("bench 40 branches r=%d %.2f ms/solve (host)\n",r,1000.0*(clock()-t)/CLOCKS_PER_SEC/20);}
 // transient vs analytic
 auto chkT=[](const char*s,double got,double want){double e=fabs(got-want)/fabs(want);printf("%s got %.8f want %.8f err %.1e %s\n",s,got,want,e,e<1e-4?"PASS":"FAIL");return e;};
 double e1,e2;
 for(int p=0;p<2;p++){double c[]={0,1,0,9,.5, 1,1,2,999.5,0, 3,2,0,1e-3,0},s[6]={0};tran(3,3,c,s,o,p?.005:.01,p?200:100,1);(p?e2:e1)=chkT("RC",o[6],9*(1-exp(-1.)));}
 printf("order ratio %.2f %s\n",e1/e2,e1/e2>3?"PASS":"FAIL");
 {double c[]={0,1,0,9,.5, 1,1,2,99.5,0, 6,2,0,1,0},s[6]={0};tran(3,3,c,s,o,1e-4,100,1);chkT("RL",o[7],.09*(1-exp(-1.)));}
 {double c[]={0,1,0,9,.5, 1,1,2,9.5,0, 6,2,3,.1,0, 3,3,0,1e-3,0},s[8]={0};tran(4,4,c,s,o,1e-4,500,1);double w=sqrt(7500.);chkT("RLC",o[9],9*(1-exp(-2.5)*(cos(w*.05)+50/w*sin(w*.05))));}
 {double c[]={0,1,0,5,.5, 1,1,2,999.5,0, 5,2,0,0,0};sim(3,3,c,o);double nv=1.752*.025852,lo=0,hi=.005;for(int i=0;i<100;i++){double I=(lo+hi)/2;if(nv*log(I/2.52e-9+1)+I*1000.568>5)hi=I;else lo=I;}chk("1N4148",o[7],lo);}
 for(int p=1;p>-2;p-=2){double c[]={0,1,0,5.0*p,.5, 1,1,2,430000,0, 1,1,3,1000,0, 7,3,2,100.0*p,0};int r=sim(4,4,c,o);double g=o[7]/o[4];printf("BJT %s r=%d gain %.3f %s\n",p>0?"NPN":"PNP",r,g,!r&&fabs(g-100)<.5?"PASS":"FAIL");}
 // special diodes: 9 V or -9 V through 330 ohm
 for(int d=16;d<19;d++)for(int p=1;p>-2;p-=2){double c[]={0,1,0,9.0*p,.5, 1,1,2,330,0, 5,2,0,(double)d,0};int r=sim(3,3,c,o);double v=o[6],i=o[7];
  bool ok=d==16?(p>0?v>.5&&v<1.2:fabs(v+5.1)<.3):d==17?fabs(fabs(v)-6.8)<.3:(p>0?i>.008&&i<.012:v>-1.2);
  printf("diode %d %+d r=%d v=%.3f i=%.5f %s\n",d,p,r,v,i,!r&&ok?"PASS":"FAIL");}
 // two independent circuits in one board give the same answers as alone
 {double c[]={0,1,0,9,.5, 1,1,0,1000,0, 0,2,0,5,.5, 1,2,0,100,0};int r=sim(3,4,c,o);printf("islands %s\n",!r&&fabs(o[4]-9/1000.5)<1e-9&&fabs(o[10]-5/100.5)<1e-9?"PASS":"FAIL");}
 // the three linear paths agree
 {double c[]={0,1,0,5,.5, 1,1,2,430000,0, 1,1,3,1000,0, 7,3,2,100,0},a[12],b[12];sim(4,4,c,a);
  for(int f=1;f<3;f++){engineForce=f;int r=sim(4,4,c,b);double e=0;for(int i=0;i<12;i++)e+=fabs(a[i]-b[i]);printf("%s agrees r=%d %s\n",f==1?"Krylov":"tableau",r,!r&&e<1e-6?"PASS":"FAIL");}engineForce=0;}
 // MOSFET: N and P switch a 1k load, gate on and off
 for(int p=1;p>-2;p-=2)for(int on=0;on<2;on++){double g=on?9:0,c[]={0,1,0,9.0*p,.5, 1,1,2,1000,0, 8,2,3,2.0*p,0, 1,3,on?1.0:0.0,10,0};int r=sim(4,4,c,o);double i=fabs(o[7]);
  printf("mosfet %+d on=%d r=%d i=%.5f %s\n",p,on,r,i,!r&&(on?i>.0085:i<1e-6)?"PASS":"FAIL");(void)g;}
 // lamp takes 1 W at rated voltage
 {double c[]={0,1,0,6,1e-3, 9,1,0,6,0};int r=sim(2,2,c,o);printf("lamp %.3f W %s\n",o[5],!r&&fabs(o[5]-1)<.01?"PASS":"FAIL");}
}
