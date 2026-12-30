import { describe, expect, it } from "vitest";
import {
  LOADING_MORPH_SEQUENCE,
  SHAPE_VERTEX_COUNT,
  generateShapePoints,
  interpolateShapePoints,
  pointsToCssPolygon,
} from "../domain/services/materialShapeGeometry";

describe("materialShapeGeometry", () => {
  it("generates bounded 96-vertex polygons for all MaterialShapes", () => {
    for (const shape of LOADING_MORPH_SEQUENCE) {
      const points = generateShapePoints(shape);
      expect(points).toHaveLength(SHAPE_VERTEX_COUNT);
      for (const point of points) {
        expect(point.x).toBeGreaterThanOrEqual(0);
        expect(point.x).toBeLessThanOrEqual(100);
        expect(point.y).toBeGreaterThanOrEqual(0);
        expect(point.y).toBeLessThanOrEqual(100);
      }
    }
  });

  it("interpolates smoothly between shapes and formats CSS polygon strings", () => {
    const circle = generateShapePoints("circle", 12);
    const clover = generateShapePoints("clover4Leaf", 12);
    const midpoint = interpolateShapePoints(circle, clover, 0.5);

    expect(midpoint).toHaveLength(12);
    expect(midpoint[0].x).toBeCloseTo((circle[0].x + clover[0].x) / 2, 4);

    const css = pointsToCssPolygon(midpoint);
    expect(css.startsWith("polygon(")).toBe(true);
    expect(css.endsWith(")")).toBe(true);
  });
});
