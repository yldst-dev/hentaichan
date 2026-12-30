import { useEffect, useMemo, useRef, useState } from "react";
import type { ReactNode } from "react";
import { motion, useReducedMotion } from "framer-motion";
import type { MaterialShapeId, PolarPoint } from "../../../domain/entities/materialShape";
import {
  LOADING_MORPH_SEQUENCE,
  generateShapePoints,
  interpolateShapePoints,
  pointsToCssPolygon,
} from "../../../domain/services/materialShapeGeometry";
import {
  toSpringTransition,
  useMotionScheme,
} from "../../context/MotionSchemeContext";

interface ExpressiveShapeMorphProps {
  readonly shape?: MaterialShapeId;
  readonly autoCycle?: boolean;
  readonly cycleIntervalMs?: number;
  readonly size?: number;
  readonly colorVar?: string;
  readonly textColorVar?: string;
  readonly onClick?: () => void;
  readonly ariaLabel?: string;
  readonly children?: ReactNode;
}

export function ExpressiveShapeMorph({
  shape = "softBurst",
  autoCycle = false,
  cycleIntervalMs = 1250,
  size = 56,
  colorVar = "var(--md-primary-container)",
  textColorVar = "var(--md-on-primary-container)",
  onClick,
  ariaLabel,
  children,
}: ExpressiveShapeMorphProps) {
  const prefersReducedMotion = useReducedMotion();
  const motionScheme = useMotionScheme();
  const [sequenceIndex, setSequenceIndex] = useState(0);
  const activeShape = autoCycle
    ? LOADING_MORPH_SEQUENCE[sequenceIndex % LOADING_MORPH_SEQUENCE.length]
    : shape;

  const targetPoints = useMemo(() => generateShapePoints(activeShape), [activeShape]);
  const [clipPath, setClipPath] = useState<string>(() =>
    pointsToCssPolygon(generateShapePoints(activeShape)),
  );
  const [rotationDeg, setRotationDeg] = useState(0);

  const currentPointsRef = useRef<readonly PolarPoint[]>(targetPoints);
  const springPosRef = useRef(1);
  const springVelRef = useRef(0);
  const fromPointsRef = useRef<readonly PolarPoint[]>(targetPoints);
  const toPointsRef = useRef<readonly PolarPoint[]>(targetPoints);
  const rafRef = useRef<number | null>(null);

  useEffect(() => {
    if (!autoCycle || prefersReducedMotion) {
      return;
    }
    const intervalId = window.setInterval(() => {
      setSequenceIndex((current) => (current + 1) % LOADING_MORPH_SEQUENCE.length);
      setRotationDeg((deg) => deg + 90);
    }, cycleIntervalMs);
    return () => window.clearInterval(intervalId);
  }, [autoCycle, cycleIntervalMs, prefersReducedMotion]);

  useEffect(() => {
    if (prefersReducedMotion) {
      currentPointsRef.current = targetPoints;
      setClipPath(pointsToCssPolygon(targetPoints));
      return;
    }

    fromPointsRef.current = currentPointsRef.current;
    toPointsRef.current = targetPoints;
    springPosRef.current = 0;
    springVelRef.current = 0;

    if (!autoCycle) {
      setRotationDeg((deg) => deg + 45);
    }

    const { stiffness, damping } = motionScheme.defaultSpatial;
    let lastTime = performance.now();

    const step = (now: number) => {
      const dt = Math.min((now - lastTime) / 1000, 0.032);
      lastTime = now;

      const displacement = springPosRef.current - 1;
      const acceleration = -stiffness * displacement - damping * springVelRef.current;
      springVelRef.current += acceleration * dt;
      springPosRef.current += springVelRef.current * dt;

      const blended = interpolateShapePoints(
        fromPointsRef.current,
        toPointsRef.current,
        springPosRef.current,
      );
      currentPointsRef.current = blended;
      setClipPath(pointsToCssPolygon(blended));

      const settled =
        Math.abs(1 - springPosRef.current) < 0.002 &&
        Math.abs(springVelRef.current) < 0.01;

      if (settled) {
        currentPointsRef.current = toPointsRef.current;
        setClipPath(pointsToCssPolygon(toPointsRef.current));
        rafRef.current = null;
        return;
      }

      rafRef.current = window.requestAnimationFrame(step);
    };

    if (rafRef.current !== null) {
      window.cancelAnimationFrame(rafRef.current);
    }
    rafRef.current = window.requestAnimationFrame(step);

    return () => {
      if (rafRef.current !== null) {
        window.cancelAnimationFrame(rafRef.current);
        rafRef.current = null;
      }
    };
  }, [
    targetPoints,
    motionScheme.defaultSpatial,
    prefersReducedMotion,
    autoCycle,
  ]);

  const rotationTransition = toSpringTransition(motionScheme.defaultSpatial);

  const shapeBody = (
    <div
      className="relative flex items-center justify-center shrink-0"
      style={{ width: size, height: size }}
    >
      <motion.div
        initial={false}
        animate={{ rotate: prefersReducedMotion ? 0 : rotationDeg }}
        transition={rotationTransition}
        style={{
          width: size,
          height: size,
          clipPath,
          backgroundColor: colorVar,
        }}
        className="absolute inset-0 transition-colors duration-200"
      />
      {children && (
        <div
          style={{ color: textColorVar }}
          className="relative z-10 flex items-center justify-center"
        >
          {children}
        </div>
      )}
    </div>
  );

  if (onClick) {
    return (
      <button
        type="button"
        onClick={onClick}
        aria-label={ariaLabel}
        className="inline-flex min-h-11 min-w-11 items-center justify-center rounded-full cursor-pointer"
      >
        {shapeBody}
      </button>
    );
  }

  return shapeBody;
}
