#include <cstdio>
#include <cmath>
#include <ctime>
extern "C" int sim(int,int,const double*,double*);
void chk(const char*s,double got,double want){double e=fabs(got-want)/fabs(want);printf("%s got %.9g want %.9g err %.1e %s\n",s,got,want,e,e<1e-6?"PASS":"FAIL");}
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
 {static double c[600],out[360];double b[]={0,1,0,9,.5};for(int i=0;i<5;i++)c[i]=b[i];for(int k=0;k<40;k++){double*q=c+5+10*k;q[0]=1;q[1]=1;q[2]=k+2;q[3]=330;q[5]=2;q[6]=k+2;}
  clock_t t=clock();int r=0;for(int i=0;i<20;i++)r|=sim(42,81,c,out);printf("bench 40 branches r=%d %.2f ms/solve (host)\n",r,1000.0*(clock()-t)/CLOCKS_PER_SEC/20);}
}
