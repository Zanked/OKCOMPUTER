import com.soundgarden.music.*;

/** Соло песен для записи: java -cp <классы мода> tools/Dump.java > takes.txt */
public class Dump {
    public static void main(String[] a) {
        java.util.Set<String> done = new java.util.HashSet<>();
        for (Song s : Songs.ALL) for (Song.Take t : s.takes) {
            if (!done.add(t.id())) continue;
            System.out.println("TAKE " + t.id() + " " + t.len() + " " + Tone.of(s.tone(t.tone())).id + " " + s.beatMs());
            for (Song.Note n : t.notes()) System.out.println("N " + n.ms() + " " + n.len() + " " + n.pitch() + " " + n.how());
        }
    }
}
