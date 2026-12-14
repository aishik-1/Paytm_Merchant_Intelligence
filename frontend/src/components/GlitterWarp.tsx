import { useEffect, useRef } from "react";
import { cn } from "@/lib/utils";

export interface GlitterWarpProps {
  className?: string;
  starCount?: number;
  speed?: number;
  colors?: string[];
}

interface Star {
  x: number;
  y: number;
  z: number;
  pz: number;
  size: number;
  twinklePhase: number;
  twinkleSpeed: number;
  color: string;
}

const DEFAULT_COLORS = ["#00baf2", "#38bdf8", "#7dd3fc", "#ffffff", "#60a5fa"];

/**
 * Full-bleed animated glittering starfield warp tunnel background.
 */
export function GlitterWarp({
  className,
  starCount = 260,
  speed = 0.012,
  colors = DEFAULT_COLORS,
}: GlitterWarpProps) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const prefersReducedMotion = window.matchMedia(
      "(prefers-reduced-motion: reduce)"
    ).matches;

    let width = window.innerWidth;
    let height = window.innerHeight;
    let dpr = Math.min(window.devicePixelRatio || 1, 2);
    let animId = 0;

    const resize = () => {
      width = window.innerWidth;
      height = window.innerHeight;
      dpr = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.floor(width * dpr);
      canvas.height = Math.floor(height * dpr);
      canvas.style.width = `${width}px`;
      canvas.style.height = `${height}px`;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };

    resize();
    window.addEventListener("resize", resize);

    const makeStar = (randomZ = false): Star => {
      const z = randomZ ? Math.random() : 1;
      return {
        x: (Math.random() - 0.5) * 2.2,
        y: (Math.random() - 0.5) * 2.2,
        z,
        pz: z,
        size: 0.7 + Math.random() * 1.8,
        twinklePhase: Math.random() * Math.PI * 2,
        twinkleSpeed: 0.03 + Math.random() * 0.06,
        color: colors[Math.floor(Math.random() * colors.length)],
      };
    };

    const stars: Star[] = Array.from({ length: starCount }, () =>
      makeStar(true)
    );

    const render = () => {
      // Deep navy-slate backdrop with subtle trail fade
      ctx.fillStyle = "rgba(10, 20, 36, 0.28)";
      ctx.fillRect(0, 0, width, height);

      const cx = width * 0.5;
      const cy = height * 0.5;
      const focal = Math.max(width, height) * 0.65;

      for (let i = 0; i < stars.length; i++) {
        const s = stars[i];
        s.pz = s.z;
        s.z -= prefersReducedMotion ? speed * 0.15 : speed;
        s.twinklePhase += s.twinkleSpeed;

        if (s.z <= 0.002) {
          stars[i] = makeStar(false);
          continue;
        }

        const sx = cx + (s.x / s.z) * focal;
        const sy = cy + (s.y / s.z) * focal;
        const px = cx + (s.x / s.pz) * focal;
        const py = cy + (s.y / s.pz) * focal;

        if (sx < -50 || sx > width + 50 || sy < -50 || sy > height + 50) {
          stars[i] = makeStar(false);
          continue;
        }

        const depthAlpha = Math.min(1, (1 - s.z) * 1.25);
        const twinkle = 0.55 + 0.45 * Math.sin(s.twinklePhase);
        const alpha = depthAlpha * twinkle;

        ctx.strokeStyle = s.color;
        ctx.globalAlpha = alpha * 0.85;
        ctx.lineWidth = Math.max(0.6, (1 - s.z) * s.size * 1.4);
        ctx.beginPath();
        ctx.moveTo(px, py);
        ctx.lineTo(sx, sy);
        ctx.stroke();

        // Glittering star head
        ctx.fillStyle = s.color;
        ctx.globalAlpha = Math.min(1, alpha * 1.1);
        ctx.beginPath();
        ctx.arc(sx, sy, Math.max(0.6, (1 - s.z) * s.size), 0, Math.PI * 2);
        ctx.fill();
      }

      ctx.globalAlpha = 1;
      animId = requestAnimationFrame(render);
    };

    // Initial solid fill so first frame is clean
    ctx.fillStyle = "#0a1424";
    ctx.fillRect(0, 0, width, height);
    animId = requestAnimationFrame(render);

    return () => {
      cancelAnimationFrame(animId);
      window.removeEventListener("resize", resize);
    };
  }, [starCount, speed, colors]);

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className={cn(
        "pointer-events-none fixed inset-0 z-0 h-full w-full",
        className
      )}
    />
  );
}

export default GlitterWarp;
