import jdk.jfr.consumer.*; import java.nio.file.*; import java.time.*; import java.util.*; import java.io.*;
/** JfrStacks.java <jfr> <out dir> <name=startISO/endISO>...: stacks with counts or weights per phase, plus GC, lock and file totals. */
public class JfrStacks {
  static String stack(RecordedEvent e){ var st=e.getStackTrace(); if(st==null) return ""; var b=new StringBuilder(); for(var f:st.getFrames()){ var m=f.getMethod(); String t=m.getType().getName(); b.append(t.substring(t.lastIndexOf('.')+1)).append('.').append(m.getName()).append(t.startsWith("com.wingedsheep")?"*":"").append(';'); } return b.toString(); }
  public static void main(String[] a) throws Exception {
    record P(String n, Instant s, Instant e){} var ps=new ArrayList<P>(); for(int i=2;i<a.length;i++){var k=a[i].split("=");var t=k[1].split("/");ps.add(new P(k[0],Instant.parse(t[0]),Instant.parse(t[1])));}
    var cpu=new HashMap<String,Long>(); var al=new HashMap<String,Double>(); var sum=new TreeMap<String,double[]>();
    try(var r=new RecordingFile(Path.of(a[0]))){ while(r.hasMoreEvents()){ var e=r.readEvent(); String p=null; for(var q:ps) if(!e.getStartTime().isBefore(q.s)&&e.getStartTime().isBefore(q.e)) p=q.n; if(p==null) continue; String t=e.getEventType().getName().replace("jdk.","");
      switch(t){ case "ExecutionSample"->cpu.merge(p+"\t"+stack(e),1L,Long::sum);
        case "ObjectAllocationSample"->al.merge(p+"\t"+e.getClass("objectClass").getName()+"\t"+stack(e),(double)e.getLong("weight"),Double::sum);
        case "GarbageCollection"->{ add(sum,p+" GC "+e.getString("name")+" pauses s",e.getDuration("sumOfPauses").toNanos()/1e9); }
        case "GCHeapSummary"->{ if("After GC".equals(e.getString("when"))) add(sum,p+" heap after GC MB",e.getLong("heapUsed")/1e6); else add(sum,p+" heap before GC MB",e.getLong("heapUsed")/1e6); }
        case "JavaMonitorEnter","ThreadPark","FileWrite","JavaMonitorWait"->{ String s=stack(e); String site=""; for(var f:s.split(";")) if(f.endsWith("*")){site=f;break;} add(sum,p+" "+t+" "+(site.isEmpty()?"(no engine frame)":site)+" s",e.getDuration().toNanos()/1e9); }
        case "CPULoad"->{ add(sum,p+" cpu jvm user",e.getFloat("jvmUser")); add(sum,p+" cpu machine",e.getFloat("machineTotal")); }
        default->{} } } }
    Files.createDirectories(Path.of(a[1]));
    try(var w=new PrintWriter(a[1]+"/cpu.tsv")){ cpu.forEach((k,v)->w.println(v+"\t"+k)); }
    try(var w=new PrintWriter(a[1]+"/alloc.tsv")){ al.forEach((k,v)->w.println(Math.round(v)+"\t"+k)); }
    try(var w=new PrintWriter(a[1]+"/sum.txt")){ sum.forEach((k,v)->w.printf("%-90s n=%.0f total=%.2f mean=%.4f max=%.3f%n",k,v[0],v[1],v[1]/v[0],v[2])); }
  }
  static void add(TreeMap<String,double[]> m,String k,double v){ var x=m.computeIfAbsent(k,z->new double[3]); x[0]++; x[1]+=v; x[2]=Math.max(x[2],v); }
}
