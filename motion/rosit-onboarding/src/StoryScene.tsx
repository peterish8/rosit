import React from "react";
import { Easing, interpolate, useCurrentFrame } from "remotion";

type Props = { dark?: boolean };

/** One illustration: a photo settles into an envelope, then comes to rest. */
export const RositWelcome: React.FC<Props> = ({ dark = false }) => {
  const frame = useCurrentFrame();
  const progress = interpolate(frame, [8, 50], [0, 1], {
    extrapolateLeft: "clamp", extrapolateRight: "clamp",
    easing: Easing.bezier(0.2, 0, 0, 1),
  });
  const p = dark
    ? { bg: "#1E181C", halo: "#37252D", paper: "#49333D", edge: "#76515D", envelope: "#8C5365", fold: "#6D3D4D", ink: "#F5E8E9", sky: "#4A5365", hill: "#536657", sun: "#CDAA76", accent: "#F0A9BC" }
    : { bg: "#FFF8F0", halo: "#F7E8E9", paper: "#FFFCF8", edge: "#DCC4C6", envelope: "#EAB8C6", fold: "#D995AA", ink: "#38272E", sky: "#D9E4EF", hill: "#AFC6AE", sun: "#F7E8BB", accent: "#A8324B" };
  const offset = (1 - progress) * -100;
  return (
    <svg width="720" height="800" viewBox="0 0 720 800" xmlns="http://www.w3.org/2000/svg">
      <rect width="720" height="800" fill={p.bg} />
      <circle cx="360" cy="390" r="278" fill={p.halo} />
      {/* Back of the envelope and a single photo, aligned on the same centre line. */}
      <rect x="104" y="375" width="512" height="282" rx="24" fill={p.fold} />
      <g transform={`translate(0 ${offset})`}>
        <rect x="205" y="150" width="310" height="390" rx="12" fill={p.paper} stroke={p.edge} strokeWidth="3" />
        <rect x="225" y="170" width="270" height="280" rx="5" fill={p.sky} />
        <circle cx="417" cy="229" r="29" fill={p.sun} />
        <path d="M225 350 Q290 275 358 343 Q430 276 495 325 V450 H225Z" fill={p.hill} />
        <path d="M225 389 Q300 336 365 389 Q435 345 495 370 V450 H225Z" fill={p.envelope} />
        <path d="M272 487 H448" stroke={p.edge} strokeWidth="5" strokeLinecap="round" />
      </g>
      {/* Opaque envelope front covers the lower edge of the print. */}
      <path d="M104 402 L360 552 L616 402 V633 Q616 657 592 657 H128 Q104 657 104 633Z" fill={p.envelope} stroke={p.edge} strokeWidth="3" strokeLinejoin="round" />
      <path d="M105 638 L282 497 M615 638 L438 497" fill="none" stroke={p.fold} strokeWidth="3" />
      <circle cx="360" cy="551" r="34" fill={p.accent} />
      <g fill={p.paper} transform="translate(360 551)">
        {[0, 60, 120, 180, 240, 300].map((angle) => <ellipse key={angle} cx="0" cy="-10" rx="4.5" ry="10" transform={`rotate(${angle})`} />)}
        <circle r="4" fill={p.accent} />
      </g>
    </svg>
  );
};
