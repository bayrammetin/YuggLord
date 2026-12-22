import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;

/**
 * Synchronized 16-bit opening & main-menu score generator.
 * Produces two lockstep loopable stems:
 *  - assets/sound/intro_drums.wav  : Soft, distant low-pass cavern drum for the night sky opening
 *  - assets/sound/intro_melody.wav : Full-bodied close percussion, foundry anvil rims & D-Dorian melodic motif
 *
 * Run from project root: java tools/IntroMusic.java
 */
final class IntroMusic {
    private static final int RATE = 22050;
    private static final double STEP = 0.18; // 16th-note pulse (~83.3 BPM)
    private static final int BARS = 8;       // Two 4-bar phrases = 128 steps = 23.04s seamless loop
    private static final int TOTAL_STEPS = BARS * 16;
    private static final int SAMPLES = (int) Math.round(RATE * STEP * TOTAL_STEPS);
    private static final double TAU = Math.PI * 2.0;

    // 4-bar (64-step) D-Dorian dark subterranean motif: {midiNote, velocityPercent}
    private static final int[][] MELODY = {
        {62, 85}, null, null, {65, 62}, {69, 78}, null, {67, 65}, null,
        {65, 74}, null, {64, 58}, null, {62, 80}, null, {57, 55}, null,

        {62, 88}, null, {65, 60}, null, {69, 82}, null, {72, 74}, null,
        {70, 78}, null, {69, 66}, null, {67, 72}, null, {65, 60}, null,

        {62, 86}, null, null, {65, 64}, {69, 80}, null, {74, 86}, null,
        {72, 72}, null, {69, 66}, null, {67, 75}, null, {64, 58}, null,

        {65, 80}, null, {64, 62}, null, {62, 84}, null, {57, 68}, null,
        {58, 74}, null, {57, 66}, null, {62, 90}, null, null, null
    };

    private static final int[] BASS_DRONE = {38, 38, 34, 36}; // D2, D2, Bb1, C2

    public static void main(String[] args) throws IOException {
        double[] distant = new double[SAMPLES];
        double[] full = new double[SAMPLES];

        for (int idx = 0; idx < TOTAL_STEPS; idx++) {
            double time = idx * STEP;
            int s = idx % 16;
            int bar = (idx / 16) % 4;

            // 1. Distant war drum stem (sparse deep beats) + Full drum foundation
            if (s == 0) {
                addDrum(distant, time, 52.0, 0.56, 0.48);
                addDrum(full, time, 52.0, 0.54, 0.56);
            } else if (s == 8) {
                addDrum(distant, time, 49.0, 0.38, 0.44);
                addDrum(full, time, 49.0, 0.48, 0.52);
            } else if (s == 6) {
                addDrum(full, time, 64.0, 0.34, 0.28);
            } else if (s == 14) {
                addDrum(distant, time, 58.0, 0.18, 0.28);
                addDrum(full, time, 58.0, 0.34, 0.30);
            }

            // 2. Syncopated mid-toms & foundry bronze anvil-rim taps on the full stem
            if (s == 3 || s == 11) {
                addDrum(full, time, 86.0, 0.24, 0.20);
            }
            if (s == 4 || s == 12) {
                addAnvilRim(full, time, s == 12 ? 0.20 : 0.14);
            }
            if (s == 15 && (bar % 2 == 1)) {
                addDrum(full, time, 74.0, 0.25, 0.21);
            }

            // 3. Bass drone pulse & tuned bronze/marimba melodic percussion on the full stem
            if (s == 0 || s == 8) {
                int bassMidi = BASS_DRONE[bar] + (s == 8 ? 7 : 0);
                addBassPulse(full, time, midiToFreq(bassMidi), 0.24);
            }
            int[] note = MELODY[idx % MELODY.length];
            if (note != null) {
                addMelodicPerc(full, time, midiToFreq(note[0]), (note[1] / 100.0) * 0.30);
            }
        }

        // Apply low-pass filter (~310 Hz) + cavern echo to distant drum stem
        lowPass(distant, 310.0);
        addCircularEcho(distant, 0.36, 0.32);
        lowPass(distant, 480.0);

        // Apply warm cavern ambience echo to full rhythmic-melodic stem
        addCircularEcho(full, 0.36, 0.18);
        lowPass(full, 4200.0);

        writeWav("assets/sound/intro_drums.wav", distant);
        writeWav("assets/sound/intro_melody.wav", full);
        System.out.println("Generated intro_drums.wav and intro_melody.wav (" + SAMPLES + " samples).");
    }

    private static void addDrum(double[] track, double startSec, double baseFreq, double amp, double dur) {
        int offset = (int) Math.round(startSec * RATE);
        int len = (int) Math.round(dur * RATE);
        double phase = 0.0;
        double bodyPhase = 0.0;
        for (int i = 0; i < len; i++) {
            double t = (double) i / RATE;
            double freq = baseFreq * (0.76 + 1.22 * Math.exp(-t / 0.042));
            phase += TAU * freq / RATE;
            bodyPhase += TAU * (baseFreq * (1.15 + 1.55 * Math.exp(-t / 0.025))) / RATE;

            double attack = Math.min(1.0, t / 0.007);
            double env = attack * Math.exp(-t * (4.8 / dur));
            double bodyEnv = attack * Math.exp(-t / 0.032);

            double tri = (2.0 / Math.PI) * Math.asin(Math.sin(phase));
            double sample = amp * (env * tri + 0.34 * bodyEnv * Math.sin(bodyPhase));
            track[(offset + i) % track.length] += sample;
        }
    }

    private static void addAnvilRim(double[] track, double startSec, double amp) {
        int offset = (int) Math.round(startSec * RATE);
        int len = (int) Math.round(0.095 * RATE);
        double[] freqs = {520.0, 815.0, 1240.0};
        for (int i = 0; i < len; i++) {
            double t = (double) i / RATE;
            double env = Math.min(1.0, t / 0.002) * Math.exp(-t / 0.022);
            double sig = 0.55 * Math.sin(TAU * freqs[0] * t)
                       + 0.32 * Math.sin(TAU * freqs[1] * t)
                       + 0.20 * Math.sin(TAU * freqs[2] * t);
            track[(offset + i) % track.length] += amp * env * sig;
        }
    }

    private static void addMelodicPerc(double[] track, double startSec, double freq, double amp) {
        int offset = (int) Math.round(startSec * RATE);
        int len = (int) Math.round(0.68 * RATE);
        for (int i = 0; i < len; i++) {
            double t = (double) i / RATE;
            double attack = Math.min(1.0, t / 0.006);
            double env1 = attack * Math.exp(-t / 0.19) * Math.min(1.0, (0.68 - t) * 14.0);
            double env2 = attack * Math.exp(-t / 0.065);
            double tri = (2.0 / Math.PI) * Math.asin(Math.sin(TAU * freq * t));
            double harm = Math.sin(TAU * freq * 2.0 * t);
            track[(offset + i) % track.length] += amp * (env1 * tri + 0.40 * env2 * harm);
        }
    }

    private static void addBassPulse(double[] track, double startSec, double freq, double amp) {
        int offset = (int) Math.round(startSec * RATE);
        int len = (int) Math.round(1.18 * RATE);
        for (int i = 0; i < len; i++) {
            double t = (double) i / RATE;
            double env = Math.min(1.0, t / 0.028) * Math.exp(-t / 0.38) * Math.min(1.0, (1.18 - t) * 10.0);
            double tri = (2.0 / Math.PI) * Math.asin(Math.sin(TAU * freq * t));
            track[(offset + i) % track.length] += amp * env * (0.78 * tri + 0.22 * Math.sin(TAU * freq * 2.0 * t));
        }
    }

    private static void lowPass(double[] buf, double cutoffHz) {
        double rc = 1.0 / (TAU * cutoffHz);
        double dt = 1.0 / RATE;
        double alpha = dt / (rc + dt);
        double y = buf[buf.length - 1];
        // Warm-up pass for seamless circular loop boundary
        for (int i = buf.length - RATE; i < buf.length; i++) {
            y += alpha * (buf[i] - y);
        }
        for (int i = 0; i < buf.length; i++) {
            y += alpha * (buf[i] - y);
            buf[i] = y;
        }
    }

    private static void addCircularEcho(double[] buf, double delaySec, double feedback) {
        int delay = (int) Math.round(delaySec * RATE);
        double[] wet = new double[buf.length];
        for (int pass = 1; pass <= 3; pass++) {
            double gain = Math.pow(feedback, pass);
            int d = delay * pass;
            for (int i = 0; i < buf.length; i++) {
                wet[(i + d) % buf.length] += buf[i] * gain;
            }
        }
        lowPass(wet, 950.0);
        for (int i = 0; i < buf.length; i++) {
            buf[i] += wet[i];
        }
    }

    private static double midiToFreq(int midi) {
        return 440.0 * Math.pow(2.0, (midi - 69) / 12.0);
    }

    private static void writeWav(String path, double[] samples) throws IOException {
        byte[] pcm = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            double clamped = Math.max(-0.98, Math.min(0.98, samples[i]));
            int val = (int) Math.round(clamped * 30500);
            pcm[i * 2] = (byte) (val & 0xff);
            pcm[i * 2 + 1] = (byte) ((val >> 8) & 0xff);
        }
        AudioFormat fmt = new AudioFormat(RATE, 16, 1, true, false);
        File out = new File(path);
        out.getParentFile().mkdirs();
        try (AudioInputStream ais = new AudioInputStream(new ByteArrayInputStream(pcm), fmt, samples.length)) {
            AudioSystem.write(ais, AudioFileFormat.Type.WAVE, out);
        }
    }
}
