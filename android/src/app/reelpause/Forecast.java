package app.reelpause;

final class Forecast {
  static double predict(int[] w, double[] weights, double bias) {
    int total = 0, nonempty = 0, peak = 0, delta = 0;
    for (int i = 0; i < 5; i++) {
      total += w[i];
      if (w[i] > 0) nonempty++;
      peak = Math.max(peak, w[i]);
      if (i > 0) delta += Math.abs(w[i] - w[i - 1]);
    }
    int[] values = {total, w[4], w[3] + w[4] - w[0] - w[1], nonempty, peak, delta};
    for (int i = 0; i < values.length; i++) bias += values[i] * weights[i];
    return 1 / (1 + Math.exp(-bias));
  }
}
