import com.soundgarden.music.*;
public class Events { public static void main(String[] a){ int[] rr=new int[19]; for(Song s:Songs.ALL){ System.out.println("SONG "+s.id+" "+s.lengthMs);
 for(Song.Take t:s.takes) System.out.println("EV 1 "+t.ms()+" solo."+t.id()+" 1 0.95 0 99 0 0");
 int tk=0; for(int p=0;p<4;p++) for(Song.Ev e:s.parts.get(p)){ if(e.taken()) continue; int inst=p<2?0:p-1; Bank.Pick k=inst==2?Bank.drum(e.hit(),s.kit,rr[Hit.drumKind(e.hit())]++):Bank.pick(inst,e.hit(),s.tone(Hit.tone(e.hit())),tk++); System.out.println("EV "+p+" "+e.ms()+" "+k.sound()+" "+k.pitch()+" "+k.gain()+" "+e.len()+" "+Hit.kind(e.hit())+" "+Hit.value(e.hit())+" "+Hit.voice(e.hit())); } } } }
