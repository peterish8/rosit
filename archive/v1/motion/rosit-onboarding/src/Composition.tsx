import { Composition } from "remotion";
import { RositWelcome } from "./StoryScene";

const DURATION = 105;

export const MyComposition = () => (
  <>
    <Composition
      id="RositWelcome"
      component={RositWelcome}
      defaultProps={{ dark: false }}
      durationInFrames={DURATION}
      fps={30}
      width={720}
      height={800}
    />
    <Composition
      id="RositWelcomeDark"
      component={RositWelcome}
      defaultProps={{ dark: true }}
      durationInFrames={DURATION}
      fps={30}
      width={720}
      height={800}
    />
  </>
);
