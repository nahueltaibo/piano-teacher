package com.nahueltaibo.pianoteacher.poc;
import java.awt.*; import java.awt.geom.*; import java.awt.image.*; import java.io.*; import java.nio.*; import java.nio.file.*; import java.util.*;
public class Check {
  static class J implements Pen { BufferedImage im; Graphics2D g; float W;
    J(float w){W=w;im=new BufferedImage((int)(w*2),720,1);g=im.createGraphics();g.scale(2,2);g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);}
    public float width(){return W;}
    public void rect(float x,float y,float w,float h,float r,int c){g.setColor(new Color(c,true));g.fill(new RoundRectangle2D.Float(x,y,w,h,2*r,2*r));}
    public void oval(float a,float b,float rx,float ry,float d,float t,int c){g.setColor(new Color(c,true));AffineTransform o=g.getTransform();g.rotate(Math.toRadians(d),a,b);Shape s=new Ellipse2D.Float(a-rx,b-ry,2*rx,2*ry);if(t>0){g.setStroke(new BasicStroke(t));g.draw(s);}else g.fill(s);g.setTransform(o);}
    public void line(float a,float b,float c2,float d,float t,int c){g.setColor(new Color(c,true));g.setStroke(new BasicStroke(t,0,0));g.draw(new Line2D.Float(a,b,c2,d));}
    public void text(String s,float x,float y,float z,int al,boolean b,int c){g.setColor(new Color(c,true));g.setFont(new Font("SansSerif",b?1:0,1).deriveFont(z*0.92f));float w=(float)g.getFontMetrics().getStringBounds(s,g).getWidth();g.drawString(s,al==0?x:al==2?x-w:x-w/2,y);}
    void save(String n)throws Exception{javax.imageio.ImageIO.write(im,"png",new File("shots/"+n+".png"));}
  }
  static String shared; static int[] hint={};
  static App app(){App a=new App(new App.Host(){public void share(String t){shared=t;}public void expect(int[] m){hint=m;}public void askForMic(){} public void connectPiano(){}});a.micOn=true;a.micStatus="Microphone is on (raw sound)";a.cableStatus="No piano on USB";a.level=.05f;return a;}
  static void ok(boolean b,String m){System.out.println((b?"ok   ":"FAIL ")+m);}
  public static void main(String[] z) throws Exception {
    new File("shots").mkdirs(); float W=800;
    // MIDI parser: running status, note-on velocity 0, realtime byte inside, program change, sysex
    java.util.List<Integer> k=new ArrayList<>(); MidiParser mp=new MidiParser(k::add);
    byte[] b={(byte)0xFE,(byte)0x90,60,64,64,(byte)0xF8,80,60,0,(byte)0xC0,5,(byte)0x80,64,0,(byte)0xF0,1,2,3,(byte)0xF7,(byte)0x91,67,1};
    mp.feed(b,0,5); mp.feed(b,5,b.length-5); ok(k.equals(Arrays.asList(60,64,67)),"midi parse "+k);
    // USB packets: note-on, clock, active sensing, velocity 0, note-off, padding, cable 1, controller, sysex, cut-off packet
    java.util.List<String> u=new ArrayList<>(); UsbMidiParser up=new UsbMidiParser(new UsbMidiParser.Listener(){public void onKey(int n,int v){u.add("+"+n+":"+v);}public void onRelease(int n){u.add("-"+n);}});
    byte[] ub={9,(byte)0x90,60,64, 15,(byte)0xF8,0,0, 15,(byte)0xFE,0,0, 9,(byte)0x90,60,0, 8,(byte)0x80,64,10, 0,0,0,0, 0x19,(byte)0x91,67,1, 11,(byte)0xB0,64,127, 4,(byte)0xF0,1,2, 9,(byte)0x90,72};
    up.feed(ub,ub.length); ok(u.equals(Arrays.asList("+60:64","-60","-64","+67:1")),"usb midi parse "+u);
    u.clear(); up.feed(new byte[64],64); up.feed(ub,0); up.feed(new byte[]{9,(byte)0x90,(byte)200,64,9,(byte)0x80,60,64},8); ok(u.isEmpty(),"usb midi ignores padding and garbage "+u);
    // unplug and quick replug: never reopen before the plug settles and the old connection is closed
    PlugState ps=new PlugState(); ok(ps.delay(0)<0,"nothing plugged in, nothing to open"); ps.attached(10); ok(ps.delay(10)==PlugState.SETTLE&&ps.delay(12)==0,"waits for the plug to settle"); ps.opened(); ok(ps.delay(20)<0,"opens once");
    ps.closing();ps.detached(); ok(ps.delay(30)<0,"unplugged: no reopen"); ps.attached(30.1);ps.attached(31); ok(ps.delay(31.2)>1.2&&ps.delay(40)==PlugState.CLOSING_CHECK,"replug waits for the old connection"); ps.closed(); ok(ps.delay(40)==0,"then reconnects");
    // learn: wrong, then right; early; chords in parts
    Player p=new Player(Song.ALL[2],true,60); for(int i=0;i<600;i++)p.advance(.016); ok(p.waiting&&p.pos==0,"learn waits at line");
    p.played(new int[]{62},0); ok(p.state[0]==Player.WRONG,"wrong turns red: "+p.message); for(int i=0;i<100;i++)p.advance(.016); ok(p.pos==0,"still waiting");
    p.played(new int[]{60},0); ok(p.target()==0,"half chord: "+p.message); p.played(new int[]{64},0); ok(p.state[0]==Player.FIXED,"corrected"); p.advance(.016); ok(p.pos>0,"moves on");
    p=new Player(Song.ALL[0],false,60); while(!p.done())p.advance(.016); ok(p.count(Player.MISSED)==14,"perform with silence misses all; "+p.result());
    Compare c=new Compare(); c.cable(60,1);c.mic(new int[]{60,67},1.02,1.12);c.cable(62,2);c.tick(4); ok(c.hit==1&&c.missed==1&&c.extra==1&&c.delayMs()==120,"compare "+c.report().replace("\n","; "));
    // audio end to end
    for(String f:new String[]{"clean","phone"}) for(boolean learn:new boolean[]{true,false}) for(int si=0;si<3;si++) song(si,learn,f);
    // screens
    App a=app(); double t=1; J j;
    a.heard(new int[]{60},false,t,t); a.frame(j=new J(W),t); j.save("home");
    a.cableOn=true;a.cableStatus="Piano on USB: Digital Piano"; a.frame(j=new J(W),t+5); j.save("home-cable");
    a.tap(60,170); t=10; a.frame(j=new J(W),t); j.save("test"); ok(a.screen==App.TEST,"open test");
    Random r=new Random(3); int guard=0; while(a.test.current()!=null&&guard++<100){t+=1;int[] n=a.test.current().show; if(r.nextInt(7)==0)n=new int[]{n[0]};if(r.nextInt(12)==0)n=a.test.current().hint;a.heard(n,false,t,t);a.frame(j=new J(W),t);if(guard==21)j.save("test-mid");}
    j.save("test-results"); System.out.println(a.test.report()); a.tap(350,170); ok(shared!=null&&shared.contains("Mic test"),"share");
    a.back(); a.frame(new J(W),t); a.tap(380,170); for(int i=0;i<20;i++){t+=1;a.heard(new int[]{60+i%5},true,t,t);if(i%6!=0)a.heard(new int[]{60+i%5},false,t+.01,t+.13);a.frame(j=new J(W),t+.15);} t+=2;a.frame(j=new J(W),t);j.save("compare");
    a.back(); a.frame(new J(W),t); a.tap(640,170); a.frame(j=new J(W),t); j.save("songs"); a.tap(330,90); a.frame(j=new J(W),t); a.tap(180,320); ok(a.screen==App.PLAY,"start song");
    double t0=t; Song so=a.player.song; for(int i=0;i<9*60;i++){t+=1/60.0;a.frame(j=new J(W),t); if(a.player.waiting&&a.player.target()>=0){int tg=a.player.target(); if(tg==4&&a.player.state[4]==0){a.heard(new int[]{65},true,t,t);} else if(tg<6&&tg!=4||a.player.state[4]==Player.WRONG&&i%40==0)a.heard(so.steps.get(tg).notes,true,t,t);} if(tg4(a)&&!new File("shots/play-wrong.png").exists()){a.frame(j=new J(W),t);j.save("play-wrong");}}
    j.save("play-wait");
    while(!a.player.done()&&t<t0+200){t+=1/60.0;a.frame(new J(W),t);if(a.player.waiting)a.heard(so.steps.get(Math.max(0,a.player.target())).notes,true,t,t);} t+=.016;a.frame(j=new J(W),t);j.save("play-done");
    a=app();t=1;a.frame(new J(W),t);a.tap(640,170);a.frame(new J(W),t);a.tap(400,90);a.frame(j=new J(W),t);a.tap(300,90);a.frame(j=new J(W),t);
    a=app();a.micOn=false;a.micStatus="Mic failed: the device refused to start it";t=1;a.frame(new J(576),t);a.tap(60,170);for(int i=0;i<4;i++){a.frame(j=new J(576),++t);a.tap(100,320);}j.save("mic-off");ok(a.test.at==0,"no prompts counted while mic is off");a.micOn=true;a.frame(new J(576),++t);a.tap(100,320);ok(a.test.at==1,"counts again when mic is on");
    // cable only, connected while the song screen is already open
    a=app();a.micOn=false;a.micStatus="Mic failed: the device refused to start it";t=1;a.frame(j=new J(576),t);a.tap(500,170);a.frame(j=new J(576),t);j.save("songs-no-input");a.cableOn=true;a.cableStatus="Piano connected: MIDI KEYBOARD";a.frame(j=new J(576),t);j.save("songs-cable-only");a.tap(180,320);
    for(int i=0;i<200*60&&!(a.player!=null&&a.player.done());i++){t+=1/60.0;a.frame(j=new J(576),t);if(a.player!=null&&a.player.waiting&&a.player.target()>=0)for(int n:a.player.expected())a.heard(new int[]{n},true,t,t);}ok(a.player!=null&&a.player.done()&&a.player.count(Player.MISSED)==0,"song played by cable alone: "+(a.player==null?"":a.player.result()));
    a.cableOn=false;a.cableStatus="Piano unplugged";a.frame(j=new J(576),t);j.save("play-unplugged");a.cableOn=true;a.back();a.back();a.frame(j=new J(576),t+9);j.save("home-cable-only");a.tap(280,170);a.heard(new int[]{60},true,t,t);a.frame(j=new J(576),t+9.1);j.save("compare-cable-only");ok(a.screen==App.COMPARE&&a.compare.hit+a.compare.missed>=0,"mic or cable opens without mic");
    a=app();a.micOn=false;a.cableRetry=true;a.cableStatus="Piano found, but USB access was refused";a.frame(j=new J(576),1);j.save("home-refused");
    System.exit(0);
  }
  static boolean tg4(App a){int g=a.player.target();return g==4&&a.player.state[4]==Player.WRONG;}
  static void song(int si,boolean learn,String cond)throws Exception{
    byte[] raw=Files.readAllBytes(Paths.get("wav2/song"+si+"-"+cond+".wav")); ShortBuffer sb=ByteBuffer.wrap(raw,44,raw.length-44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(); float[] x=new float[sb.remaining()]; for(int i=0;i<x.length;i++)x[i]=sb.get()/32768f;
    final Player p=new Player(Song.ALL[si],learn,60); final java.util.List<String> log=new ArrayList<>();
    NoteDetector d=new NoteDetector((m,s,o,h)->{p.played(m,(h-o)/44100.0);if(p.message.length()>0)log.add(p.message);});
    float[] q=new float[441]; for(int i=0;i+441<=x.length;i+=441){System.arraycopy(x,i,q,0,441);d.setExpected(p.expected());d.feed(q,441);p.advance(.01);}
    System.out.println("song "+si+" "+cond+" "+(learn?"learn  ":"perform")+": "+p.result()+(p.done()?"":" NOT DONE")+" "+log);
  }
}
