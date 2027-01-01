package in.pocketmic.app;

final class Signal {
    private Signal() {}
    static float process(short[] samples, int count, float gain) {
        gain = Math.max(0f, Math.min(1f, gain));
        double energy = 0.0;
        for (int i = 0; i < count; i++) {
            int s = samples[i];
            energy += (double) s * s;
            samples[i] = (short) Math.round(s * gain);
        }
        return count == 0 ? 0f : (float) (Math.sqrt(energy / count) / 32768.0);
    }
}
