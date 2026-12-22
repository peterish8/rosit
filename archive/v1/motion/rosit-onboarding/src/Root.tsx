import { MyComposition } from "./Composition";
import { ArtDirectedComposition } from "./ArtDirectedComposition";
import { continueRender, delayRender, staticFile } from "remotion";
import { useEffect, useState } from "react";

const FontLoader: React.FC = () => {
  const [handle] = useState(() => delayRender("Loading rosit typefaces"));
  useEffect(() => {
    const fonts = [
      new FontFace("Rosit Fraunces", `url(${staticFile("fonts/fraunces.ttf")})`, { weight: "100 900" }),
      new FontFace("Rosit DM Sans", `url(${staticFile("fonts/dm_sans.ttf")})`, { weight: "100 900" }),
      new FontFace("Rosit Caveat", `url(${staticFile("fonts/caveat.ttf")})`, { weight: "100 900" }),
    ];
    Promise.all(fonts.map((font) => font.load()))
      .then((loaded) => loaded.forEach((font) => document.fonts.add(font)))
      .catch(() => undefined)
      .finally(() => continueRender(handle));
  }, [handle]);
  return null;
};

export const RemotionRoot: React.FC = () => {
  return (
    <>
      <FontLoader />
      <MyComposition />
      <ArtDirectedComposition />
    </>
  );
};
