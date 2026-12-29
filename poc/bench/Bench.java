package com.nahueltaibo.pianoteacher.poc;
import java.io.*; import java.nio.*; import java.nio.file.*; import java.util.*;
public class Bench {
  // columns: open=exact pitch set without hints; hint=all expected heard with hints; falseOK=wrong expected note accepted
  public static void main(String[] a) throws Exception {
    Map<String,double[]> agg=new TreeMap<>();
    File[] fs=new File("wav").listFiles(); Arrays.sort(fs);
    for(File f:fs){ if(!f.getName().endsWith(".wav")) continue;
      byte[] raw=Files.readAllBytes(f.toPath()); ShortBuffer sb=ByteBuffer.wrap(raw,44,raw.length-44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
      float[] x=new float[sb.remaining()]; for(int i=0;i<x.length;i++) x[i]=sb.get()/32768f;
      List<double[]> truth=new ArrayList<>();
      for(String l:Files.readAllLines(Paths.get(f.getPath().replace(".wav",".txt")))){String[] p=l.split(" ");double[] d=new double[p.length];for(int i=0;i<d.length;i++)d[i]=Double.parseDouble(p[i]);truth.add(d);}
      String[] n=f.getName().replace(".wav","").split("-"); String key=n[2]+" "+n[0];
      double[] r=agg.computeIfAbsent(key,k->new double[8]);
      List<Object[]> open=run(x,truth,0), hint=run(x,truth,1), wrong=run(x,truth,2);
      r[0]+=truth.size();
      boolean[] used=new boolean[open.size()];
      for(double[] t:truth){ Set<Integer> w=set(t);
        Set<Integer> o=near(open,t[0],used); if(o.equals(w)) r[1]++; else if(a.length>0&&key.contains(a[0])) System.out.println(f.getName()+" want "+w+" got "+o);
        if(near(hint,t[0],null).containsAll(w)) r[2]++;
        Set<Integer> bad=near(wrong,t[0],null); boolean fa=false; for(int m:w) {int d=OFF[truth.indexOf(t)%6]; if(bad.contains(m+d)&&!w.contains(m+d)) fa=true;} if(fa) r[3]++;
      }
      for(boolean u:used) if(!u) r[4]++;
      for(Object[] e:hint){ r[5]+=(Double)e[2]; r[6]++; }
    }
    System.out.printf("%-16s %6s %8s %8s %8s %8s %8s%n","case","n","exact%","hinted%","wrongOK%","extra%","delayMs");
    for(Map.Entry<String,double[]> e:agg.entrySet()){double[] r=e.getValue();System.out.printf("%-16s %6.0f %8.1f %8.1f %8.1f %8.1f %8.0f%n",e.getKey(),r[0],100*r[1]/r[0],100*r[2]/r[0],100*r[3]/r[0],100*r[4]/r[0],1000*r[5]/r[6]);}
  }
  static final int[] OFF={-12,-2,-1,1,2,12};
  static Set<Integer> set(double[] t){Set<Integer> s=new TreeSet<>();for(int i=1;i<t.length;i++)s.add((int)t[i]);return s;}
  static Set<Integer> near(List<Object[]> ev,double t,boolean[] used){Set<Integer> s=new TreeSet<>();for(int i=0;i<ev.size();i++){double o=(Double)ev.get(i)[0];if(o>t-.05&&o<t+.1){for(int m:(int[])ev.get(i)[1])s.add(m);if(used!=null)used[i]=true;}}return s;}
  static List<Object[]> run(float[] x,List<double[]> truth,int mode){
    final List<Object[]> out=new ArrayList<>();
    NoteDetector d=new NoteDetector((m,s,o,h)->out.add(new Object[]{o/44100.0,m,(h-o)/44100.0}));
    for(String k:new String[]{"fluxMargin","openThreshold","expectedThreshold","ownWanted","ownOpen","octaveWanted","octaveOpen","releaseRatio"}) if(System.getProperty(k)!=null) try{NoteDetector.class.getDeclaredField(k).setFloat(d,Float.parseFloat(System.getProperty(k)));}catch(Exception e){throw new RuntimeException(e);}
    float[] b=new float[441]; int ti=0;
    for(int i=0;i+441<=x.length;i+=441){ while(ti+1<truth.size()&&truth.get(ti+1)[0]-.05<=i/44100.0-.15) ti++;
      if(mode>0){ List<Integer> e=new ArrayList<>(); for(int m:set(truth.get(ti))) if(mode==1)e.add(m); else e.add(m+OFF[ti%6]); int[] q=new int[e.size()];for(int j=0;j<q.length;j++)q[j]=e.get(j); d.setExpected(q);}
      System.arraycopy(x,i,b,0,441); d.feed(b,441);} return out; }
}
