
\header { tagline = ##f }
\layout { indent = 0\cm \context { \Score \remove "Bar_number_engraver" } }

global = { \key g \major \time 6/8 \partial 8 }

right = \relative g' { \global
  d8 | g4 g8 g4 a8 | b4. b4 b8 | a4 g8 a4 b8 | g2. |
  b4. b4 c8 | d4. d | c4 b8 c4 d8 b2. |
  g4. g4 a8 | b4. b | a4 g8 a4 b8 | g4.
  fis4 fis8 | g4 g8 g4 a8 | b4. b4 b8 | a4 g8 a4 b8 | g4. ~g4 \bar "|."
}

left = \relative g { \global
  d'8 | g,4 r8 <b d>4 r8 | g4 r8 <b d>4 r8 | fis4 r8 <c' d>4 r8 | g4 r8 <b d>4 r8 |
  g4 r8 d'4 c8 | b4 a8 g4. | fis4 r8 <c' d>4 r8 | g4 r8 <b d>4 r8 |
  g4 r8 <b d>4 r8 | g4 r8 <b d>4 r8 | fis4 r8 <c' d>4 r8 | g4
  r8 d'4 d8 | g,4 r8 b4 a8 | g8 b c d4 r8 | fis,4 r8 <c' d>4 r8 | <g b>4. ~<g b>4 \bar "|."
}

verse = \lyricmode {
  The it -- sy bit -- sy spi -- der crawled up the wa -- ter spout.
  Down came the rain and washed the spi -- der out!
  Up came the sun and dried up all the rain.
  And the it -- sy bit -- sy spi -- der went up the spout a -- gain.
} 

kords = \chordmode { \set ChordNames.midiInstrument = "acoustic guitar (steel)"
  \set chordChanges = ##t d,8 | g,2. | g,2. | d,2.:7 | g,2. |
  \set chordChanges = ##f g,2. | d,2.:7 | \set chordChanges = ##t d,2.:7 | g,2. |
  \set chordChanges = ##f g,2. | e,2.:m | \set chordChanges = ##t e,2.:m | g,2. |
  g,2. | g,2. | d,2.:7 | g,4. ~g,4 \bar "|."
}

\score {
  \new PianoStaff <<
    \new ChordNames { \kords }
    \new Staff = "right" \with { midiInstrument = "clarinet" }
    \right
    \addlyrics { \verse }
    \new Staff = "left" \with { midiInstrument = "acoustic grand" }
    { \clef bass \left }
  >>
  \layout { }
  \midi { \context { \ChordNames midiMaximumVolume = #0.8 }
    \tempo 4.=112
  }
}
