package com.appblocker.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Waves
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** How a guide section renders. */
enum class GuideKind { TRUTHS, RULES, STEPS, PLAIN }

/** One entry in a section. [term] is the gradient serif-italic label used by TRUTHS cards
 *  (e.g. a thinker's name); a blank [title] renders body-only (a plain paragraph card). */
data class GuideItem(val title: String, val body: String, val term: String? = null)

data class GuideSection(val label: String, val kind: GuideKind, val items: List<GuideItem>)

/** A full guide for one hard moment, rendered by ScenarioGuide in the block screen's poster style. */
data class Scenario(
    val id: String,
    val hubTitle: String,
    val hubSubtitle: String,
    val icon: ImageVector,
    val colors: List<Color>,
    val kicker: String,
    val title: String,
    val subtitle: String,
    val sections: List<GuideSection>,
    val closing: String,
)

private fun rule(title: String, body: String) = GuideItem(title, body)
private fun truth(name: String, headline: String, body: String) = GuideItem(headline, body, term = name)

// For the moment itself, so one thought and then what to do, a line each. Somebody who opens this
// is not here to read. GuidanceLengthTest keeps it short.
val SCENARIOS: List<Scenario> = listOf(

    // 1. I relapsed
    Scenario(
        id = "relapse",
        hubTitle = "I relapsed",
        hubSubtitle = "Right after a slip: stop the spiral.",
        icon = Icons.Filled.Refresh,
        colors = listOf(Color(0xFFFB7185), Color(0xFFE11D48)),
        kicker = "A SLIP, NOT A COLLAPSE",
        title = "Get Up Clean",
        subtitle = "The next ten minutes matter more than the last ten.",
        sections = listOf(
            GuideSection("Hold this", GuideKind.TRUTHS, listOf(
                truth("Epictetus", "Your response is yours", "“It's not what happens to you, but how you react to it that matters.” It is over. What you do next is still open."),
            )),
            GuideSection("Right now", GuideKind.STEPS, listOf(
                GuideItem("Get up and move", "Leave the room before your mind starts writing the story."),
                GuideItem("Cold water", "Face or shower, thirty seconds."),
                GuideItem("Burn it off", "Twenty push-ups or a hard two-minute walk."),
                GuideItem("Close it", "Say it once: “That happened. It's done.” Then move on."),
            )),
            GuideSection("Kill the spiral", GuideKind.RULES, listOf(
                rule("The second thought is the trap", "The slip cost you minutes. “I've already ruined it” costs you the week."),
                rule("Win the next hour", "Not forever. Just the next hour, then the next."),
                rule("Close the door it came through", "Tired? Bored and alone in bed? Change that one thing for tomorrow."),
                rule("Keep the walls up", "Adult pack on, Strict Mode running. Above all when you feel strong."),
            )),
        ),
        closing = "You are not your worst ten minutes.\nYou are what you do in the next ten.",
    ),

    // 2. Can't focus
    Scenario(
        id = "focus",
        hubTitle = "Can't focus",
        hubSubtitle = "Time to work, and your mind won't settle.",
        icon = Icons.Filled.School,
        colors = listOf(Color(0xFF14B8A6), Color(0xFF22C55E)),
        kicker = "STOP WAITING TO FEEL READY",
        title = "Just Begin",
        subtitle = "Focus follows action. Start, and your mind catches up.",
        sections = listOf(
            GuideSection("Hold this", GuideKind.TRUTHS, listOf(
                truth("William James", "Bring the mind back", "“The faculty of voluntarily bringing back a wandering attention is the very root of judgment, character, and will.” Focus isn't never drifting. It's coming back."),
            )),
            GuideSection("Clear the deck", GuideKind.RULES, listOf(
                rule("Phone in another room", "A phone you can see drains attention even while you ignore it."),
                rule("One tab, one task", "Close the rest."),
                rule("Block first", "Start a Pomodoro or a Strict session before you begin."),
            )),
            GuideSection("The two-minute start", GuideKind.STEPS, listOf(
                GuideItem("Make it tiny", "Open the book to page one. Write one line."),
                GuideItem("Set the timer", "Twenty-five minutes, one task."),
                GuideItem("Start ugly", "You can fix a bad draft, not a blank page."),
                GuideItem("Get through the start", "The first ten minutes are the hardest."),
            )),
            GuideSection("Keep going", GuideKind.RULES, listOf(
                rule("Break without a screen", "Stand, stretch, walk. A scroll undoes the break."),
                rule("Park the thought", "Write the distraction down and go back to the last line you read."),
            )),
        ),
        closing = "Discipline is doing it before you feel like it.\nBegin, and the feeling shows up.",
    ),

    // 3. Feeling lazy
    Scenario(
        id = "lazy",
        hubTitle = "Feeling lazy",
        hubSubtitle = "No energy, no motivation: move anyway.",
        icon = Icons.Filled.Bolt,
        colors = listOf(Color(0xFFFB923C), Color(0xFFF97316)),
        kicker = "MOTION BEFORE MOTIVATION",
        title = "Move First",
        subtitle = "You act, and the feeling arrives.",
        sections = listOf(
            GuideSection("Hold this", GuideKind.TRUTHS, listOf(
                truth("Marcus Aurelius", "Rise to your work", "“At dawn, when you struggle to get out of bed, tell yourself: I am rising to do the work of a human being.” You were made to act."),
            )),
            GuideSection("The five-minute rule", GuideKind.STEPS, listOf(
                GuideItem("Pick one thing", "The smallest useful move."),
                GuideItem("Promise five minutes", "You may quit after five. You rarely will."),
                GuideItem("Move your body into it", "Shoes on. Document open. One dish in hand."),
                GuideItem("Ride it", "Go as far as it takes you, and stop without guilt."),
            )),
            GuideSection("Make it easy", GuideKind.RULES, listOf(
                rule("Half beats zero", "Ten minutes, one paragraph, a short workout."),
                rule("Body before brain", "Daylight and movement first. “Lazy” is often just too little of both."),
                rule("Lock out the scroll", "Flip Quick Block on and decide once."),
            )),
        ),
        closing = "You don't need motivation.\nYou need the first move. The rest follows.",
    ),

    // 4. Can't sleep
    Scenario(
        id = "sleep",
        hubTitle = "Can't sleep",
        hubSubtitle = "Late-night phone, racing mind.",
        icon = Icons.Filled.Bedtime,
        colors = listOf(Color(0xFF6366F1), Color(0xFF8B5CF6)),
        kicker = "THE PHONE IS THE PROBLEM",
        title = "Put It Down",
        subtitle = "The scroll doesn't help you sleep. It takes the sleep away.",
        sections = listOf(
            GuideSection("Hold this", GuideKind.TRUTHS, listOf(
                truth("Thomas Dekker", "The golden chain", "“Sleep is the golden chain that ties health and our bodies together.” Don't let the phone cut it."),
            )),
            GuideSection("Put the phone to bed", GuideKind.RULES, listOf(
                rule("It sleeps in another room", "The biggest change of all. Buy an alarm clock."),
                rule("Screens off an hour early", "Bright light tells your brain it's noon."),
                rule("There is no “five minutes”", "At night it is always an hour."),
            )),
            GuideSection("Wind down", GuideKind.STEPS, listOf(
                GuideItem("Dim the room", "Low light, cool and dark."),
                GuideItem("Empty your head", "Write tomorrow's worries and tasks on paper."),
                GuideItem("Breathe out long", "In four, out six, for two minutes."),
                GuideItem("Read something boring", "On paper."),
            )),
            GuideSection("Still awake?", GuideKind.RULES, listOf(
                rule("Don't watch the clock", "Turn it away."),
                rule("Get up, don't reach", "After twenty minutes, sit somewhere dim and dull until you're sleepy. Never the phone."),
                rule("One rough night is fine", "Trying hard keeps you awake."),
            )),
        ),
        closing = "Protect your sleep like a foundation:\neverything else is built on it.",
    ),

    // 5. Urge to scroll
    Scenario(
        id = "scroll",
        hubTitle = "Urge to scroll",
        hubSubtitle = "The pull to grab your phone right now.",
        icon = Icons.Filled.Waves,
        colors = listOf(Color(0xFFF0598A), Color(0xFFB5179E)),
        kicker = "A WAVE, NOT AN ORDER",
        title = "Ride It Out",
        subtitle = "The urge rises, peaks and falls within minutes, fed or not.",
        sections = listOf(
            GuideSection("Hold this", GuideKind.TRUTHS, listOf(
                truth("Epictetus", "Master yourself", "“No man is free who is not master of himself.” You don't have to master the phone, only the reach for it."),
            )),
            GuideSection("Ride the wave", GuideKind.STEPS, listOf(
                GuideItem("Name it", "“This is an urge, not a need.”"),
                GuideItem("Give it ten minutes", "Not forever. Just ten minutes."),
                GuideItem("Move", "Stand, leave the room, ten push-ups, cold water."),
                GuideItem("Watch it shrink", "Every wave you outlast makes the next one weaker."),
            )),
            GuideSection("Make it harder", GuideKind.RULES, listOf(
                rule("Put the phone away", "Out of your hand, out of the room if you can."),
                rule("Flip Quick Block on", "Make the app impossible, not just tempting."),
                rule("Have something ready", "A book on the desk, a walk. Decide now, not in the middle of an urge."),
                rule("Ask what you really need", "Usually you're bored or tired. Rest, move, or call someone."),
            )),
        ),
        closing = "Every urge you don't obey makes the next one quieter.\nYou're training your brain. Train it well.",
    ),

    // 6. Overwhelmed
    Scenario(
        id = "overwhelmed",
        hubTitle = "Overwhelmed",
        hubSubtitle = "Too much at once, mind spinning.",
        icon = Icons.Filled.Spa,
        colors = listOf(Color(0xFF38BDF8), Color(0xFF3B82F6)),
        kicker = "BODY FIRST, THEN THE PROBLEM",
        title = "Slow It Down",
        subtitle = "Calm the body first, then face the list.",
        sections = listOf(
            GuideSection("Hold this", GuideKind.TRUTHS, listOf(
                truth("Seneca", "Suffer less in your head", "“We suffer more often in imagination than in reality.” Deal with what is on the desk today."),
            )),
            GuideSection("Settle the body", GuideKind.STEPS, listOf(
                GuideItem("Breathe out long", "In for four, out for six, five times."),
                GuideItem("Land in the room", "Feel your feet and the chair. Name three things you can see."),
                GuideItem("One glass of water", "Drink it slowly."),
            )),
            GuideSection("Empty your head", GuideKind.RULES, listOf(
                rule("Put it all on paper", "Every worry and task. The paper remembers, so you can stop."),
                rule("Choose one next step", "Do it, cross it off, choose again."),
                rule("Sort what's yours", "Keep what you can change. Set the rest down."),
                rule("Now, later or never", "Most “urgent” things aren't."),
                rule("Cut the noise", "Turn the blocks on and give your head some quiet."),
            )),
        ),
        closing = "You don't have to carry it all at once.\nOne breath, one page, one next thing.",
    ),
)
