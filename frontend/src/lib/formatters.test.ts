import { describe, expect, it } from 'vitest';
import { formatSalaryRange } from './formatters';
import { jobSummarySchema, salaryRangeSchema } from './schemas';
import { MOCK_JOBS } from '../test/mocks/fixtures';

describe('formatSalaryRange', () => {
  it('formats BRL, USD, and EUR salary ranges according to currency', () => {
    const brl = formatSalaryRange({ min: 15000, max: 20000, currency: 'BRL' });
    expect(brl).toContain('R$');
    expect(brl).toContain('15.000');
    expect(brl).toContain('20.000');

    const usd = formatSalaryRange({ min: 6000, max: 8500, currency: 'USD' });
    expect(usd).toContain('$6,000');
    expect(usd).toContain('$8,500');

    const eur = formatSalaryRange({ min: 5500, max: 7000, currency: 'EUR' });
    expect(eur).toContain('€');
    expect(eur).toContain('5.500');
    expect(eur).toContain('7.000');
  });

  it('handles open-ended and missing salary ranges cleanly', () => {
    expect(formatSalaryRange(null)).toBe('Faixa salarial não informada');
    expect(formatSalaryRange({ min: null, max: null, currency: 'BRL' })).toBe(
      'Faixa salarial não informada',
    );
    expect(formatSalaryRange({ min: 5000, max: null, currency: 'USD' })).toBe(
      'A partir de $5,000',
    );
    expect(formatSalaryRange({ min: null, max: 9000, currency: 'USD' })).toBe('Até $9,000');
  });
});

describe('Zod API schemas', () => {
  it('coerces BigDecimal JSON string values in SalaryRange', () => {
    const parsed = salaryRangeSchema.parse({
      min: '16000.00',
      max: '20000.50',
      currency: 'BRL',
    });
    expect(parsed.min).toBe(16000);
    expect(parsed.max).toBe(20000.5);
  });

  it('validates backend JobSummaryResponse payloads strictly', () => {
    const parsed = jobSummarySchema.parse(MOCK_JOBS[0]);
    expect(parsed.market).toBe('NATIONAL_BR');
    expect(parsed.totalScore).toBe(88);
  });
});
