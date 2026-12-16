
\new Staff <<
\clef treble \key bes \major {
      \time 6/8 \partial 2.     
      \relative d' {
	d4 f8 es4 g8 | f8 g a bes4. | d,4 f8 es4 g8 | f8 d bes c4. \bar"" \break
        d8 d f es es g | f8 g a bes4. | d8 d bes es es d | c8 bes a bes4. \bar"" \break
      }
    }
%\new Lyrics \lyricmode {
%}
>>
\layout { indent = #0 }
\midi { \tempo 4. = 56 }
