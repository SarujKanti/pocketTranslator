
\header { tagline = ##f }
\paper { #(set-paper-size "a4") }
global = { \key c \major \time 4/4 }

chordNames = { \set Staff.midiInstrument = #"acoustic guitar (nylon)"
  \chordmode { \global \override ChordName.font-size = #-1
  g,4\p e, g, e, | g,8 g, e, a, g, g, e,4 |
  f, d, f, d, | g,8 f, e, d, e, c, c,4 \bar "|."
} }

melody = \relative c'' { \global \set Staff.midiInstrument = "vibraphone" \autoBeamOff
  g4 e g8 g e4 | g8 g e a g g e4 |
  f8 f d d f f d4 | g8 ([f]) e ([d]) e c c4 \bar "|."
}

verse = \lyricmode {
  Rain, rain, go a -- way,
  come a -- gain a -- no -- ther day,
  lit -- tle Ar -- thur wants to play,
  rain, rain, go a -- way,
}

\score {
  <<
    \new ChordNames \chordNames
    \melody
    \addlyrics { \verse }
  >>
  \layout { indent = 0 line-width = 110\mm \context { \Score \remove "Bar_number_engraver" } }
  \midi { \tempo 4=100 }
}
