import React from "react";
import { interpolate, spring, useCurrentFrame, useVideoConfig } from "remotion";

type Props = { dark?: boolean };
type Palette = {
  canvas: string;
  surface: string;
  soft: string;
  rose: string;
  petal: string;
  petalLight: string;
  accent: string;
  ink: string;
  muted: string;
  foreground: string;
};

const light: Palette = {
  canvas: "#A8324B",
  surface: "#FFFCF8",
  soft: "#C65E79",
  rose: "#F0A9BC",
  petal: "#FFFCF8",
  petalLight: "#F7E8E6",
  accent: "#A8324B",
  ink: "#38272E",
  muted: "#76636A",
  foreground: "#FFFCF8",
};
const darkPalette: Palette = {
  canvas: "#1E181C",
  surface: "#2A2026",
  soft: "#502936",
  rose: "#8C5365",
  petal: "#8C5365",
  petalLight: "#A96A7E",
  accent: "#F0A9BC",
  ink: "#F5E8E9",
  muted: "#C0AAB3",
  foreground: "#F5E8E9",
};

const serif = '"Rosit Fraunces", Georgia, serif';
const sans = '"Rosit DM Sans", Arial, sans-serif';
const hand = '"Rosit Caveat", cursive';
const clampedFade = (frame: number, start: number, end: number) =>
  interpolate(frame, [start, end], [0, 1], { extrapolateLeft: "clamp", extrapolateRight: "clamp" });

const FlowerMark: React.FC<{ palette: Palette; size: number }> = ({ palette: p, size }) => (
  <svg width={size} height={size} viewBox="0 0 100 100" aria-hidden="true">
    <g fill={p.accent}>
      <ellipse cx="50" cy="25" rx="13" ry="25" />
      <ellipse cx="50" cy="25" rx="13" ry="25" transform="rotate(60 50 50)" />
      <ellipse cx="50" cy="25" rx="13" ry="25" transform="rotate(120 50 50)" />
      <ellipse cx="50" cy="25" rx="13" ry="25" transform="rotate(180 50 50)" />
      <ellipse cx="50" cy="25" rx="13" ry="25" transform="rotate(240 50 50)" />
      <ellipse cx="50" cy="25" rx="13" ry="25" transform="rotate(300 50 50)" />
    </g>
    <circle cx="50" cy="50" r="10" fill={p.surface} />
  </svg>
);

const StatusBar: React.FC<{ palette: Palette }> = ({ palette: p }) => (
  <div
    style={{
      position: "absolute",
      top: 48,
      left: 52,
      right: 52,
      display: "flex",
      justifyContent: "space-between",
      alignItems: "center",
      color: p.foreground,
      fontFamily: sans,
      fontSize: 17,
      fontWeight: 500,
    }}
  >
    <span>9:41</span>
    <svg width="72" height="17" viewBox="0 0 72 17" aria-hidden="true">
      <g fill={p.foreground}>
        <rect x="1" y="9" width="3" height="6" rx="1" />
        <rect x="6" y="6" width="3" height="9" rx="1" />
        <rect x="11" y="3" width="3" height="12" rx="1" />
        <path d="M27 6c5-5 13-5 18 0l-2 2c-4-3.7-10-3.7-14 0l-2-2Zm4 4c2.8-2.6 7.2-2.6 10 0l-2 2c-1.7-1.4-4.3-1.4-6 0l-2-2Z" />
        <circle cx="36" cy="15" r="1.5" />
        <rect x="53" y="3" width="17" height="11" rx="3" fill="none" stroke={p.ink} strokeWidth="1.6" />
        <rect x="70.5" y="6" width="1.5" height="5" rx=".7" />
        <rect x="55.5" y="5.5" width="12" height="6" rx="1.5" />
      </g>
    </svg>
  </div>
);

const FilmTexture: React.FC = () => (
  <svg
    style={{ position: "absolute", inset: 0, width: "100%", height: "100%", opacity: 0.14, pointerEvents: "none" }}
    aria-hidden="true"
  >
    <filter id="rosit-paper-grain">
      <feTurbulence type="fractalNoise" baseFrequency=".68" numOctaves="2" seed="19" />
      <feColorMatrix type="saturate" values="0" />
      <feComponentTransfer><feFuncA type="table" tableValues="0 .3" /></feComponentTransfer>
    </filter>
    <rect width="100%" height="100%" filter="url(#rosit-paper-grain)" />
  </svg>
);

const Bloom: React.FC<{ palette: Palette; frame: number; fps: number }> = ({ palette: p, frame, fps }) => {
  const glowIn = spring({ frame: frame - 37, fps, config: { damping: 24, stiffness: 35 } });
  const breath = Math.sin((Math.max(0, frame - 90) / fps) * Math.PI * 1.15);
  return (
    <div
      style={{
        position: "absolute",
        left: "50%",
        top: 427,
        width: 446,
        height: 446,
        marginLeft: -223,
        borderRadius: "50%",
        display: "grid",
        placeItems: "center",
        opacity: glowIn,
        scale: 0.94 + glowIn * 0.06 + breath * 0.012,
      }}
    >
      <div
        style={{
          position: "absolute",
          inset: 0,
          borderRadius: "50%",
          background: "radial-gradient(circle, " + p.surface + " 0%, " + p.rose + " 40%, transparent 73%)",
          opacity: p.accent === "#A8324B" ? 0.92 : 0.46,
        }}
      />
      <div
        style={{
          position: "relative",
          width: 252,
          height: 252,
          rotate: (frame < 90 ? 0 : Math.sin((frame - 90) / fps) * 1.5) + "deg",
          filter: p.accent === "#A8324B"
            ? "drop-shadow(0 0 30px rgba(255, 252, 248, .58)) drop-shadow(0 18px 30px rgba(92, 27, 49, .24))"
            : "drop-shadow(0 18px 25px rgba(0, 0, 0, .28))",
        }}
      >
        {Array.from({ length: 6 }, (_, index) => {
          const petalIn = spring({
            frame: frame - 42 - index * 5,
            fps,
            config: { damping: 18, stiffness: 55 },
          });
          const scale = interpolate(petalIn, [0, 1], [0.25, 1]);
          return (
            <div
              key={index}
              style={{
                position: "absolute",
                left: "50%",
                top: "50%",
                width: 78,
                height: 137,
                marginLeft: -39,
                marginTop: -132,
                borderRadius: "52% 52% 48% 48% / 50% 50% 40% 40%",
                transformOrigin: "50% 96%",
                transform: "rotate(" + index * 60 + "deg) scale(" + scale + ")",
                background: index % 2 === 0 ? p.petal : p.petalLight,
                border: "1px solid " + p.surface,
                boxShadow: "0 0 22px rgba(255, 252, 248, .36), inset 0 2px 12px rgba(255, 255, 255, .58)",
                opacity: petalIn,
              }}
            />
          );
        })}
        <div
          style={{
            position: "absolute",
            left: "50%",
            top: "50%",
            width: 48,
            height: 48,
            marginLeft: -24,
            marginTop: -24,
            borderRadius: "50%",
            background: p.accent,
            border: "5px solid " + p.surface,
            boxShadow: "0 3px 18px " + p.rose,
            opacity: spring({ frame: frame - 83, fps, config: { damping: 18, stiffness: 80 } }),
          }}
        />
      </div>
    </div>
  );
};

export const RositWelcomeArt: React.FC<Props> = ({ dark = false }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();
  const p = dark ? darkPalette : light;
  const wordmark = clampedFade(frame, 8, 26);
  const title = clampedFade(frame, 26, 52);
  const features = clampedFade(frame, 154, 180);
  const tagline = clampedFade(frame, 190, 216);

  return (
    <div
      style={{
        position: "absolute",
        inset: 0,
        overflow: "hidden",
        color: p.foreground,
        background:
          "radial-gradient(ellipse at 50% 47%, " + p.rose + " 0%, transparent 49%), " +
          "radial-gradient(ellipse at 19% 18%, " + p.soft + " 0%, transparent 40%), " +
          "linear-gradient(153deg, " + p.canvas + " 0%, " + p.soft + " 57%, " + p.rose + " 100%)",
      }}
    >
      <div
        style={{
          position: "absolute",
          inset: 0,
          background:
            "radial-gradient(ellipse at 77% 72%, " + p.surface + " 0%, transparent 34%)",
          opacity: dark ? 0.10 : 0.40,
        }}
      />
      <FilmTexture />
      <StatusBar palette={p} />

      <div
        style={{
          position: "absolute",
          top: 116,
          left: 0,
          right: 0,
          display: "flex",
          justifyContent: "center",
          alignItems: "center",
          gap: 10,
          opacity: wordmark,
          translate: "0px " + interpolate(wordmark, [0, 1], [8, 0]) + "px",
        }}
      >
          <FlowerMark palette={{ ...p, accent: p.foreground, surface: p.canvas }} size={28} />
          <span style={{ fontFamily: serif, fontSize: 29, color: p.foreground, letterSpacing: -0.4 }}>rosit</span>
      </div>

      <div
        style={{
          position: "absolute",
          left: 70,
          right: 70,
          top: 235,
          textAlign: "center",
          fontFamily: serif,
          fontSize: 58,
          lineHeight: 1.02,
          fontWeight: 500,
          letterSpacing: -1.6,
          color: p.foreground,
          opacity: title,
          translate: "0px " + interpolate(title, [0, 1], [15, 0]) + "px",
        }}
      >
        A place for
        <br />
        the little things.
      </div>

      <Bloom palette={p} frame={frame} fps={fps} />

      <div
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          top: 405,
          textAlign: "center",
          fontFamily: sans,
          fontSize: 15,
          fontWeight: 600,
          letterSpacing: 3.1,
          color: p.ink,
          opacity: features,
          translate: "0px " + interpolate(features, [0, 1], [10, 0]) + "px",
        }}
      >
        PHOTOS&nbsp;&nbsp;·&nbsp;&nbsp;NOTES&nbsp;&nbsp;·&nbsp;&nbsp;VOICE
      </div>
      <div
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          top: 1092,
          textAlign: "center",
          fontFamily: hand,
          fontSize: 39,
          color: p.accent,
          opacity: tagline,
          translate: "0px " + interpolate(tagline, [0, 1], [8, 0]) + "px",
        }}
      >
        Little things, forever.
      </div>
    </div>
  );
};
