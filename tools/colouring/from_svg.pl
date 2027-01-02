#!/usr/bin/perl
# Turns the colouring folders' SVG drawings into the app's finger-colouring format.
#
#   perl tools/colouring/from_svg.pl <folder holding the three WordBloom_*_Colouring_Activities>
#
# Writes app/src/main/assets/read/en/colour/sketch_<class>.txt. The "color" drawings are read:
# they have the same shapes as the outlines, with the colour each shape may take.
use strict;
use warnings;

my $from = shift or die "usage: $0 <folder>\n";
my $out = 'app/src/main/assets/read/en/colour';
my $TO_BOX = 300 / 256;          # the SVGs are 256 wide, the app's drawings 300
my $INK = '#253047';
my %RENAME = (Ladybug => 'Ladybird');

for my $class (qw(Nursery LKG UKG)) {
    my $dir = "$from/WordBloom_${class}_20_Colouring_Activities";
    my @rows = do {
        open my $m, '<', "$dir/manifest.csv" or die "$dir: $!";
        my @lines = <$m>;
        shift @lines;
        grep { @$_ > 4 } map { s/\s+$//; [split /,/] } @lines;
    };
    open my $w, '>:raw', "$out/sketch_\L$class\E.txt" or die $!;
    print $w "# $class\'s \"Colour Items\": pictures in a 300 x 300 box, coloured in with a finger.\r\n";
    print $w "# Made by tools/colouring/from_svg.pl; the format is explained in Sketches.kt.\r\n";
    for my $row (@rows) {
        my $title = $RENAME{$row->[1]} // $row->[1];
        (my $name = lc $title) =~ s/[^a-z0-9]+/_/g;
        open my $s, '<', "$dir/$row->[5]" or die "$dir/$row->[5]: $!";
        my $svg = do { local $/; <$s> };
        print $w "\r\ndrawing $name | $title\r\n";
        print $w "$_\r\n" for parts($svg);
    }
    close $w;
    print "$class: ", scalar @rows, " pictures\n";
}

sub num { my $n = sprintf '%.1f', shift; $n =~ s/\.0$//; $n eq '-0' ? '0' : $n }

sub parts {
    my $svg = shift;
    my @stack = ([$TO_BOX, 0, 0]);          # scale, x shift, y shift
    my @parts;
    while ($svg =~ /<(\/?)(g|rect|ellipse|polygon|path)\b([^>]*?)\/?>/g) {
        my ($close, $tag, $rest) = ($1, $2, $3);
        if ($close) { pop @stack if $tag eq 'g'; next }
        my %a = $rest =~ /([a-z-]+)="([^"]*)"/g;
        my ($s, $tx, $ty) = @{ $stack[-1] };
        if ($tag eq 'g') {
            my ($gx, $gy, $gs) = (0, 0, 1);
            if (my $t = $a{transform}) {
                ($gx, $gy, $gs) = $t =~ /^translate\(([-\d.]+) ([-\d.]+)\) scale\(([\d.]+)\)$/
                    or die "transform not understood: $t\n";
            }
            push @stack, [$s * $gs, $s * $gx + $tx, $s * $gy + $ty];
            next;
        }
        # The white sheet behind every drawing
        next if $tag eq 'rect' && !$a{stroke} && ($a{width} // 0) == 256;

        my $X = sub { num($s * $_[0] + $tx) };
        my $Y = sub { num($s * $_[0] + $ty) };
        my $L = sub { num($s * $_[0]) };
        my ($shape, $size);
        if ($tag eq 'rect') {
            $shape = join ' ', 'r', $X->($a{x}), $Y->($a{y}), $L->($a{width}), $L->($a{height}), $L->($a{rx} // 0);
            $size = $s * ($a{width} > $a{height} ? $a{width} : $a{height});
        } elsif ($tag eq 'ellipse') {
            $shape = join ' ', 'e', $X->($a{cx}), $Y->($a{cy}), $L->($a{rx}), $L->($a{ry});
            $size = 2 * $s * ($a{rx} > $a{ry} ? $a{rx} : $a{ry});
        } elsif ($tag eq 'polygon') {
            my @n = $a{points} =~ /-?[\d.]+/g;
            my @p;
            push @p, $X->($n[$_]), $Y->($n[$_ + 1]) for grep { $_ % 2 == 0 } 0 .. $#n;
            $shape = "p @p";
            $size = extent(@n) * $s;
        } else {
            $shape = 'd ' . path($a{d}, $X, $Y);
            $size = extent($a{d} =~ /-?[\d.]+/g) * $s;
        }

        my $fill = uc($a{fill} // 'none');
        my $width = num($s * ($a{'stroke-width'} // 0));
        if ($fill eq 'NONE') {
            push @parts, "line $INK $width: $shape";
        } elsif ($fill eq '#343A40' && $size < 16) {
            push @parts, "ink #343A40 0: $shape";            # an eye or a button
        } elsif ($fill eq '#FFFFFF' && $size < 10) {
            push @parts, "dot #FFFFFF 0: $shape";            # the light in an eye
        } else {
            push @parts, "fill $fill $width: $shape";
        }
    }
    return @parts;
}

sub extent {
    my @n = @_;
    my ($lo, $hi) = ($n[0], $n[0]);
    for (@n) { $lo = $_ if $_ < $lo; $hi = $_ if $_ > $hi }
    return $hi - $lo;
}

# Moves absolute SVG path data into the app's box, as M, L, C, Q and Z only: the shorthands
# H and V become lines, and an arc becomes curves.
sub path {
    my ($d, $X, $Y) = @_;
    my (@out, @at, @start);
    while ($d =~ /([A-Za-z])([^A-Za-z]*)/g) {
        my ($c, $numbers) = ($1, $2);
        my @n = $numbers =~ /-?(?:\d+\.?\d*|\.\d+)/g;
        my $to = sub { join ' ', map { $_ % 2 ? $Y->($_[$_]) : $X->($_[$_]) } 0 .. $#_ };
        if ($c eq 'Z') {
            push @out, 'Z';
            @at = @start;
        } elsif ($c eq 'M' || $c eq 'L') {
            push @out, "$c " . $to->(@n);
            @start = @n[0, 1] if $c eq 'M';
            @at = @n[-2, -1];
        } elsif ($c eq 'C' || $c eq 'Q') {
            push @out, "$c " . $to->(@n);
            @at = @n[-2, -1];
        } elsif ($c eq 'H') {
            for my $x (@n) { @at = ($x, $at[1]); push @out, 'L ' . $to->(@at) }
        } elsif ($c eq 'V') {
            for my $y (@n) { @at = ($at[0], $y); push @out, 'L ' . $to->(@at) }
        } elsif ($c eq 'A') {
            while (my @g = splice @n, 0, 7) {
                push @out, map { 'C ' . $to->(@$_) } arc(@at, @g);
                @at = @g[5, 6];
            }
        } else {
            die "path command not understood: $c\n";
        }
    }
    return join ' ', @out;
}

# The curves of an SVG arc from (x1, y1): the usual move from its end points to its centre.
sub arc {
    my ($x1, $y1, $rx, $ry, $turn, $large, $sweep, $x2, $y2) = @_;
    my $pi = 4 * atan2(1, 1);
    my ($cos, $sin) = (cos($turn * $pi / 180), sin($turn * $pi / 180));
    my $px = $cos * ($x1 - $x2) / 2 + $sin * ($y1 - $y2) / 2;
    my $py = -$sin * ($x1 - $x2) / 2 + $cos * ($y1 - $y2) / 2;
    my $grow = $px**2 / $rx**2 + $py**2 / $ry**2;
    if ($grow > 1) { $rx *= sqrt $grow; $ry *= sqrt $grow }
    my $top = $rx**2 * $ry**2 - $rx**2 * $py**2 - $ry**2 * $px**2;
    my $f = sqrt(($top > 0 ? $top : 0) / ($rx**2 * $py**2 + $ry**2 * $px**2));
    $f = -$f if $large == $sweep;
    my ($qx, $qy) = ($f * $rx * $py / $ry, -$f * $ry * $px / $rx);
    my $cx = $cos * $qx - $sin * $qy + ($x1 + $x2) / 2;
    my $cy = $sin * $qx + $cos * $qy + ($y1 + $y2) / 2;
    my $from = atan2(($py - $qy) / $ry, ($px - $qx) / $rx);
    my $span = atan2((-$py - $qy) / $ry, (-$px - $qx) / $rx) - $from;
    $span -= 2 * $pi if !$sweep && $span > 0;
    $span += 2 * $pi if $sweep && $span < 0;
    my $pieces = int(abs($span) / ($pi / 2) - 1e-9) + 1;
    my $step = $span / $pieces;
    my $k = 4 / 3 * sin($step / 4) / cos($step / 4);
    my $point = sub {
        my ($u, $v) = @_;
        return ($cx + $cos * $rx * $u - $sin * $ry * $v, $cy + $sin * $rx * $u + $cos * $ry * $v);
    };
    return map {
        my ($a, $b) = ($from + $_ * $step, $from + ($_ + 1) * $step);
        [ $point->(cos($a) - $k * sin($a), sin($a) + $k * cos($a)),
          $point->(cos($b) + $k * sin($b), sin($b) - $k * cos($b)),
          $point->(cos($b), sin($b)) ]
    } 0 .. $pieces - 1;
}
