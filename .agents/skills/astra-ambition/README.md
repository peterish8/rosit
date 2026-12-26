# ✦ Astra Ambition

**A Codex skill · Made for GPT-6.3 Astra**

Give it a problem and one thing you can’t afford to break. It helps Codex question the first fix, try a better one when it makes sense, and show you what changed.

### 👀 When would I use it?

| You say | Ask for this back |
| --- | --- |
| “Search feels slow.” | Time to the first correct result before and after, with stale results checked. |
| “This bug only shows up on my phone.” | The first wrong moment in a sanitized recording and a way to reproduce it. |
| “Can we simplify this code?” | A small cleanup with evidence that existing callers still work. |
| “Should we build a dashboard?” | A cheaper experiment to see whether a single alert solves the problem. |

For a typo or a straightforward edit, just ask Codex directly.

### 🔭 When “make it better” gets you stuck

- **Speed** · Ask what work could disappear to hit 10×. Check first use and repeat use separately.
- **Altitude** · Ask whether faster feedback matters more than a faster build.
- **Depth** · Ask what could silently make a cached result wrong.
- **Range** · Borrow an idea from another field, then test its limits.

**Still hard to describe?** Ask for three versions of one error message. Pick your favorite and see how the same idea works on a new error.

[Chase AI’s video](https://www.youtube.com/watch?v=bs5dZr_g2NU&t=452s) explains the author’s four angles. The [worked example](references/ambition.md) applies them to CI.

### 🌱 Try it in a minute

1. Unzip the download. Review [SKILL.md](SKILL.md) and the optional [measurement script](scripts/compare.py).
2. Copy the whole **astra-ambition** folder into your project's **.agents/skills/** directory. Check that the file is at `.agents/skills/astra-ambition/SKILL.md`. Keep any local edits if you already have a copy.
3. Open the project in Codex, select GPT-6.3 Astra if available, and type **$astra-ambition**. If it doesn’t appear, restart Codex and reopen the project.

**Try this first** in a repository you can safely edit.

```text
$astra-ambition Find one thing that makes the main user flow harder than it needs to be. Show me how to reproduce it. Suggest a small fix and tell me what might break. Wait before editing.
```

**Ready to implement?** Follow up with this.

```text
Apply the agreed fix locally. Repeat the same check before and after. Test the behavior we wanted to protect. Show me the evidence and anything you couldn’t verify. Don’t deploy.
```

### 💙 Where the ideas came from

- [The author of this essay](https://x.com/addyosmani/status/2128026328871952420) inspired the question “Could we remove this step entirely?” His essay also informed our earlier ambitious-agent-work skill.
- [The pstack author](https://x.com/poteto/article/2094457600259842065) and [pstack](https://x.com/poteto/article/2097732320606507506) inspired tracing a feature from the user’s action to a check on the actual result.
- [OpenAI’s Astra guidance](https://developers.openai.com/blog/rethinking-skills-and-prompts-for-gpt-6-astra) informed the short core instructions and eight optional guides.
- This independent adaptation includes a [before-and-after calculator](references/measurement.md).

### 🧪 What counts as proof?

The [measurement example](references/measurement.md) demonstrates a layout change. It does not measure reading time or benchmark this skill.

The calculator needs Python 3.9+ only if you choose to run it. The skill doesn’t change your model or switch on persistent mode. Keep secrets and private data out of shared examples.
