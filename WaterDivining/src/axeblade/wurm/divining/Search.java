package axeblade.wurm.divining;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Where the water source can be, from pendulum readings.
 *
 * How the server answers (Locates.locateSpring in server.jar):
 * - it looks for water sources in a square of "range" tiles each way from your tile
 *   (range = 10 x the pendulum material's modifier: 9 to 12, 10 for most),
 * - takes the one nearest to you in a straight line,
 * - and reports how far it is as the larger of the east-west and north-south tile distances:
 *   0 frantically, 1 rapidly, 2 circle, 3-4 starting to move, 5-range faint tugs.
 * - "seems dead" also comes at random when there is water (a failed roll), so it rules nothing out.
 *
 * One water source: every reading's ring must hold it. More than one: each reading is about the
 * nearest one, so the rings may not all meet. Then the tiles that fit the most readings are shown,
 * and tiles closer to a reading spot (in a straight line) than its smallest distance stay ruled out:
 * no water source can be there, however many there are.
 */
final class Search {

	static final class Reading {
		final int x, y, min, max;
		final String what;

		Reading(int x, int y, int min, int max, String what) {
			this.x = x; this.y = y; this.min = min; this.max = max; this.what = what;
		}

		String distance() {
			return min == max ? min + (min == 1 ? " tile" : " tiles") : min + "-" + max + " tiles";
		}
	}

	final List<Reading> readings = new ArrayList<>();
	/** the tiles that fit the most readings */
	final List<int[]> best = new ArrayList<>();
	/** how many readings the best tiles fit */
	int bestScore = 0;
	/** bumped on every change: the drawing rebuilds when it changes */
	int version = 0;

	void clear() {
		readings.clear();
		best.clear();
		bestScore = 0;
		version++;
	}

	void add(Reading r) {
		readings.add(r);
		compute();
	}

	boolean undo() {
		if (readings.isEmpty()) return false;
		readings.remove(readings.size() - 1);
		compute();
		return true;
	}

	/** true when every reading fits one water source */
	boolean allFit() {
		return !readings.isEmpty() && bestScore == readings.size();
	}

	boolean found() {
		return allFit() && best.size() == 1;
	}

	static int cheb(int ax, int ay, int bx, int by) {
		return Math.max(Math.abs(ax - bx), Math.abs(ay - by));
	}

	void compute() {
		best.clear();
		bestScore = 0;
		version++;
		if (readings.isEmpty()) return;
		int reach = 0;
		int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE;
		for (Reading r : readings) {
			reach = Math.max(reach, r.max);
			x0 = Math.min(x0, r.x); y0 = Math.min(y0, r.y);
			x1 = Math.max(x1, r.x); y1 = Math.max(y1, r.y);
		}
		for (int x = x0 - reach; x <= x1 + reach; x++) {
			for (int y = y0 - reach; y <= y1 + reach; y++) {
				int score = 0;
				boolean ruledOut = false;
				for (Reading r : readings) {
					int dx = x - r.x, dy = y - r.y;
					if (dx * dx + dy * dy < r.min * r.min) { ruledOut = true; break; }
					int d = Math.max(Math.abs(dx), Math.abs(dy));
					if (d >= r.min && d <= r.max) score++;
				}
				if (ruledOut || score == 0) continue;
				if (score > bestScore) { bestScore = score; best.clear(); }
				if (score == bestScore) best.add(new int[] { x, y });
			}
		}
	}

	/** the smallest box around the best tiles: x0, y0, x1, y1 */
	int[] bounds() {
		int[] b = { Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE };
		for (int[] t : best) {
			b[0] = Math.min(b[0], t[0]); b[1] = Math.min(b[1], t[1]);
			b[2] = Math.max(b[2], t[0]); b[3] = Math.max(b[3], t[1]);
		}
		return b;
	}

	List<int[]> bestSorted() {
		List<int[]> l = new ArrayList<>(best);
		Collections.sort(l, (a, b) -> a[1] != b[1] ? a[1] - b[1] : a[0] - b[0]);
		return l;
	}
}
