import { Composition } from "remotion";
import { RositWelcomeArt } from "./ArtDirectedScene";

const DURATION = 330;

export const ArtDirectedComposition = () => (
  <>
    <Composition
      id="RositWelcomeArt"
      component={RositWelcomeArt}
      defaultProps={{ dark: false }}
      durationInFrames={DURATION}
      fps={30}
      width={720}
      height={1280}
    />
    <Composition
      id="RositWelcomeArtDark"
      component={RositWelcomeArt}
      defaultProps={{ dark: true }}
      durationInFrames={DURATION}
      fps={30}
      width={720}
      height={1280}
    />
  </>
);
