import { contrastRatio } from '../contrast';
import { CONTRAST_PAIRS, FORBIDDEN_TEXT_PAIRS, palette } from '../tokens';

describe('design token contrast (WCAG 2.x)', () => {
  it('matches known reference values', () => {
    expect(contrastRatio('#000000', '#FFFFFF')).toBeCloseTo(21, 1);
    expect(contrastRatio(palette.ink, palette.chalk)).toBeCloseTo(14.48, 1);
  });

  it.each(CONTRAST_PAIRS)('$name passes $min:1', ({ fg, bg, min }) => {
    expect(contrastRatio(fg, bg)).toBeGreaterThanOrEqual(min);
  });

  it.each(FORBIDDEN_TEXT_PAIRS)('$name is documented as failing and must not be used for text', ({ fg, bg }) => {
    expect(contrastRatio(fg, bg)).toBeLessThan(4.5);
  });
});
