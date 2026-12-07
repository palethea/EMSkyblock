package net.emskyblock.client.hud;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Snapping a dragged element to the screen's edges and center and to the other elements, with guide lines. */
public final class HudSnapping {
	public static final int SNAP_DISTANCE = 8;
	public static final int STACK_GAP = 4;

	private HudSnapping() {
	}

	public record Bounds(int x, int y, int width, int height) {
		public int right() {
			return x + width;
		}

		public int bottom() {
			return y + height;
		}
	}

	public enum GuideAxis {
		HORIZONTAL,
		VERTICAL
	}

	public record GuideLine(GuideAxis axis, int coordinate) {
	}

	public record SnapResult(HudPlacement.Position position, List<GuideLine> guides) {
		public static SnapResult free(HudPlacement.Position position) {
			return new SnapResult(position, List.of());
		}
	}

	public static SnapResult snap(
		HudPlacement.Position candidate,
		Bounds moving,
		Collection<Bounds> others,
		int screenWidth,
		int screenHeight
	) {
		int x = candidate.x();
		int y = candidate.y();
		List<Integer> xTargets = new ArrayList<>();
		List<Integer> yTargets = new ArrayList<>();
		List<GuideLine> guides = new ArrayList<>();

		xTargets.add(HudPlacement.MARGIN);
		xTargets.add((screenWidth - moving.width()) / 2);
		xTargets.add(screenWidth - HudPlacement.MARGIN - moving.width());
		yTargets.add(HudPlacement.MARGIN);
		yTargets.add((screenHeight - moving.height()) / 2);
		yTargets.add(screenHeight - HudPlacement.MARGIN - moving.height());

		for (Bounds other : others) {
			xTargets.add(other.x());
			xTargets.add(other.right() - moving.width());
			xTargets.add(other.right() + STACK_GAP);
			xTargets.add(other.x() - STACK_GAP - moving.width());
			xTargets.add(other.x() + (other.width() - moving.width()) / 2);

			yTargets.add(other.y());
			yTargets.add(other.bottom() - moving.height());
			yTargets.add(other.bottom() + STACK_GAP);
			yTargets.add(other.y() - STACK_GAP - moving.height());
			yTargets.add(other.y() + (other.height() - moving.height()) / 2);
		}

		AxisSnap xSnap = snapAxis(x, xTargets);
		AxisSnap ySnap = snapAxis(y, yTargets);
		if (xSnap.snapped()) {
			guides.add(new GuideLine(GuideAxis.VERTICAL, xSnap.guideCoordinate()));
		}
		if (ySnap.snapped()) {
			guides.add(new GuideLine(GuideAxis.HORIZONTAL, ySnap.guideCoordinate()));
		}

		int clampedX = clamp(xSnap.value(), 0, Math.max(0, screenWidth - moving.width()));
		int clampedY = clamp(ySnap.value(), 0, Math.max(0, screenHeight - moving.height()));
		return new SnapResult(new HudPlacement.Position(clampedX, clampedY), List.copyOf(guides));
	}

	private record AxisSnap(int value, boolean snapped, int guideCoordinate) {
	}

	private static AxisSnap snapAxis(int value, List<Integer> targets) {
		int best = value;
		int bestDistance = SNAP_DISTANCE + 1;
		int guide = value;
		for (int target : targets) {
			int distance = Math.abs(value - target);
			if (distance <= SNAP_DISTANCE && distance < bestDistance) {
				bestDistance = distance;
				best = target;
				guide = target;
			}
		}

		return new AxisSnap(best, bestDistance <= SNAP_DISTANCE, guide);
	}

	private static int clamp(int value, int min, int max) {
		return Math.min(max, Math.max(min, value));
	}
}
