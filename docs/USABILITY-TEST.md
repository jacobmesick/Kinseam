# Testing Kinseam with real people

The test suite checks the code. It cannot tell you whether someone who has never seen Kinseam can find their way around it. This kit is for that: sit next to another DJ or VJ while they try five everyday tasks, and write down what happens.

It takes about 30 minutes per person. Three to five people are enough to find most of the big problems.

## Before they arrive

- Use a fresh install, or reset the layouts (View > Layouts > Reset Layouts) and close all panels.
- Plug in a MIDI controller and play music the microphone or line input can hear.
- Have a timer ready (a phone is fine), plus this page or a printout of the observation sheet below.
- Do not open the manual for them. If they open it themselves, note when.

## What to tell them

Read this out, more or less word for word:

> "I'm testing Kinseam, not you. If something is hard, that's Kinseam's fault, and it's exactly what I need to find. Please think out loud: say what you're looking for, what you expect to happen, and what surprises you. I'll stay quiet while you work, even if you get stuck. That's on purpose. If you want to give up on a task, say so and we'll move on."

Then stay quiet. The hardest part of the test is not helping. If they are stuck for more than three minutes, say "Let's move on" and mark the task as not finished.

## The five tasks

Give one task at a time, on a card or read out. Start the timer when you finish reading. Stop it when they say they're done, or when they give up.

1. **Load a brush.** "Find a brush called Smoke Trail and draw with it."
   - Done when: a Smoke Trail stroke is on the canvas.
2. **Map a knob.** "Make a knob on the controller change the line weight."
   - Done when: turning the knob changes the weight.
3. **Start the output.** "Send the picture out over Spout (or NDI) so another program can show it."
   - Done when: the LIVE badge is showing.
4. **Record.** "Keep the last 30 seconds of the show so you could post them, then save them."
   - Done when: the replay is saved as an MP4.
5. **Recover from a mistake.** Draw a few strokes for them, then say: "Oops, someone just cleared the canvas." Press File > New. Then say: "Get the drawing back."
   - Done when: the strokes are back.

## Observation sheet

Copy this table for each person.

| Task | Time | Finished? | Wrong turns (menus opened, things tried) | What they said | Severity |
|---|---|---|---|---|---|
| 1 Load a brush | | | | | |
| 2 Map a knob | | | | | |
| 3 Start output | | | | | |
| 4 Record | | | | | |
| 5 Recover | | | | | |

Severity:
- **3:** they could not finish the task.
- **2:** they finished, but only after a long detour or real frustration.
- **1:** a small stumble or a moment of hesitation.
- **0:** it went smoothly.

## Afterwards

Ask three questions, and write the answers down word for word:

1. "What was the most confusing moment?"
2. "Was there anything you expected to be there and couldn't find?"
3. "Would you use this live on a stream? What would stop you?"

## Turning notes into changes

- Put every problem with severity 2 or 3 on one list, and count how many people hit each one.
- A problem two or more people hit is a real problem. Fix it before adding new features.
- Write each problem down as what the person tried to do, not as a fix ("looked for MIDI under Settings", not "move the MIDI menu"). The fix comes later.
- After changes, run the same five tasks with someone new and compare the times.

## Rough targets

These are guesses for a first run, to compare against later:

| Task | Good | Needs work |
|---|---|---|
| Load a brush | under 30 s | over 1 min |
| Map a knob | under 1 min | over 2 min |
| Start output | under 30 s | over 1 min |
| Record | under 1 min | over 2 min |
| Recover | under 15 s | over 45 s |
