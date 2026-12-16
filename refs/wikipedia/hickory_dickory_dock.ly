
\new Staff <<
\clef treble \key d \major {
      \time 6/8 \partial 2.
      \relative fis' {
	fis8 g a a b cis | d4.~ d4 a8 | fis8 g a a b cis | d4.~ d4 \bar"" \break
        a8 | d4 d8 cis4 cis8 | b4 b8 a4. | a8 b a g fis e | d4.~ d4. \bar"" \break
      }
    }
%\new Lyrics \lyricmode {Hickory Dickory Dock, The bird looked  at the clock, The clock struck tow, she ran away, Hickory Dickory Dock}
%}
>>
\layout { indent = #0 }
\midi { \tempo 4. = 63 }
