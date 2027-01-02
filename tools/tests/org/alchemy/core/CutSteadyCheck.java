package org.alchemy.core;
import java.awt.geom.*; import java.util.*;
/** The same glass cut over and over comes out the same every time: the threads that help must not disturb each other */
public class CutSteadyCheck { static String key(List<AlcCells.Cell> l){ StringBuilder b=new StringBuilder(); for(AlcCells.Cell c:l) b.append(Arrays.hashCode(c.poly)).append(','); return b.toString(); }
 public static void main(String[] z){ long end=System.currentTimeMillis()+(z.length > 0 ? Integer.parseInt(z[0]) : 15)*1000L; int cuts=0,bad=0; double ms=0; int timed=0;
  for(int s=0;System.currentTimeMillis()<end;s++){ int n=60+s%40*5; float[] x=new float[n],y=new float[n]; for(int i=0;i<n;i++){ double t=i/(n-1.0); x[i]=(float)(250+1200*t); y[i]=(float)(500+(60+s%7*20)*Math.sin(t*(6+s%19)+s)); }
   AlcCells.Params p=new AlcCells.Params(); p.size=24+s%5*7;p.gap=s%4*2;p.seed=s; String first=null;
   for(int k=0;k<8;k++){ Area r=AlcCells.band(x,y,n,60+s%9*21); long t=System.nanoTime(); String q=key(AlcCells.plan(r,x,y,n,p)); if(s>4){ms+=(System.nanoTime()-t)/1e6;timed++;} cuts++; if(first==null)first=q; else if(!q.equals(first))bad++; } }
  System.out.printf("%d cuts, %d came out different from the same cut before, %.1f ms a cut%n",cuts,bad,ms/Math.max(1,timed)); System.exit(bad == 0 && cuts > 100 ? 0 : 1); } }
