import type { MaterialShapeId, PolarPoint } from "../entities/materialShape";

export const SHAPE_VERTEX_COUNT = 96;

export const LOADING_MORPH_SEQUENCE: readonly MaterialShapeId[] = [
  "softBurst",
  "cookie9Sided",
  "clover4Leaf",
  "oval",
  "sunny",
];

function sampleRadius(shape: MaterialShapeId, angle: number): { rx: number; ry: number } {
  switch (shape) {
    case "circle":
      return { rx: 48, ry: 48 };
    case "clover4Leaf": {
      const lobe = Math.cos(4 * (angle - Math.PI / 4));
      const r = 40.5 + 7.5 * Math.sign(lobe) * Math.pow(Math.abs(lobe), 0.78);
      return { rx: r, ry: r };
    }
    case "cookie9Sided": {
      const r = 43.2 + 4.8 * Math.cos(9 * angle);
      return { rx: r, ry: r };
    }
    case "softBurst": {
      const wave = Math.cos(10 * angle);
      const r = 41.2 + 6.8 * Math.sign(wave) * Math.pow(Math.abs(wave), 0.85);
      return { rx: r, ry: r };
    }
    case "sunny": {
      const r = 42.4 + 5.6 * Math.cos(8 * angle);
      return { rx: r, ry: r };
    }
    case "oval":
      return { rx: 48, ry: 37 };
    case "arch": {
      const cosA = Math.cos(angle);
      const sinA = Math.sin(angle);
      if (sinA <= 0) {
        return { rx: 47, ry: 47 };
      }
      const boxLimitX = Math.abs(cosA) > 0.0001 ? 47 / Math.abs(cosA) : 47;
      const boxLimitY = Math.abs(sinA) > 0.0001 ? 47 / Math.abs(sinA) : 47;
      const squareR = Math.min(boxLimitX, boxLimitY);
      const smoothed = 47 + (squareR - 47) * 0.72;
      return { rx: smoothed, ry: smoothed };
    }
  }
}

export function generateShapePoints(
  shape: MaterialShapeId,
  vertexCount: number = SHAPE_VERTEX_COUNT,
): readonly PolarPoint[] {
  const points: PolarPoint[] = [];
  for (let index = 0; index < vertexCount; index += 1) {
    const angle = (index / vertexCount) * Math.PI * 2 - Math.PI / 2;
    const { rx, ry } = sampleRadius(shape, angle);
    points.push({
      x: 50 + rx * Math.cos(angle),
      y: 50 + ry * Math.sin(angle),
    });
  }
  return points;
}

export function interpolateShapePoints(
  from: readonly PolarPoint[],
  to: readonly PolarPoint[],
  progress: number,
): readonly PolarPoint[] {
  const count = Math.min(from.length, to.length);
  const blended: PolarPoint[] = [];
  for (let index = 0; index < count; index += 1) {
    const start = from[index];
    const end = to[index];
    blended.push({
      x: start.x + (end.x - start.x) * progress,
      y: start.y + (end.y - start.y) * progress,
    });
  }
  return blended;
}

export function pointsToCssPolygon(points: readonly PolarPoint[]): string {
  const coords = points
    .map((point) => `${point.x.toFixed(2)}% ${point.y.toFixed(2)}%`)
    .join(", ");
  return `polygon(${coords})`;
}
