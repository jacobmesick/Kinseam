import java.io.BufferedReader;
import java.io.InputStreamReader;

/** RobotDrag, over and over in one program: a line of words between tabs for each thing to do (\n in a word is Enter), and "done" back */
public final class RobotLoop {

    public static void main(String[] a) throws Exception {
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        for (String s; (s = in.readLine()) != null;) {
            org.alchemy.core.RobotDrag.main(s.replace("\\n", "\n").split("\t"));
            System.out.println("done");
        }
    }
}
