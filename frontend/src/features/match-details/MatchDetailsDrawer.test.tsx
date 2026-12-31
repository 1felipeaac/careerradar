import { describe, expect, it } from 'vitest';
import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { renderWithProviders } from '../../test/test-utils';
import { AppRoutes } from '../../App';

describe('MatchDetailsDrawer', () => {
  it('opens drawer with international breakdown, matched vs missing skills, redFlags, and EN tailoring suggestions', async () => {
    const user = userEvent.setup();
    renderWithProviders(<AppRoutes />, { route: '/' });

    const intlJobTitle = await screen.findByRole('button', {
      name: 'Staff Distributed Systems Engineer (LATAM)',
    });
    await user.click(intlJobTitle);

    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('Breakdown da Pontuação')).toBeInTheDocument();
    expect(within(dialog).getByText('Viabilidade de Inglês')).toBeInTheDocument();
    expect(within(dialog).getByText('gemini-helium')).toBeInTheDocument();

    // Matched vs Missing skills
    expect(within(dialog).getByText('Skills Compatíveis (3)')).toBeInTheDocument();
    expect(within(dialog).getByText('Skills Faltantes (2)')).toBeInTheDocument();
    expect(within(dialog).getByText('Kubernetes')).toBeInTheDocument();

    // Red flags
    expect(within(dialog).getByText('Pontos de Atenção / Red Flags')).toBeInTheDocument();
    expect(
      within(dialog).getByText('On-call rotation required once per month'),
    ).toBeInTheDocument();

    // Tailoring suggestions in English for INTERNATIONAL job
    expect(within(dialog).getByText('Idioma da vaga: English (EN)')).toBeInTheDocument();
    const suggestionText = within(dialog).getByText(
      /Highlight distributed payments resilience and idempotency metrics in English/i,
    );
    expect(suggestionText.closest('ol')).toHaveAttribute('lang', 'en');
  });

  it('displays PT-BR tailoring suggestions for NATIONAL_BR jobs', async () => {
    const user = userEvent.setup();
    renderWithProviders(<AppRoutes />, { route: '/' });

    const brJobTitle = await screen.findByRole('button', {
      name: 'Senior Backend Java Engineer',
    });
    await user.click(brJobTitle);

    const dialog = await screen.findByRole('dialog');
    expect(await within(dialog).findByText('Idioma da vaga: Português (PT-BR)')).toBeInTheDocument();
    const suggestionText = within(dialog).getByText(
      /Destaque arquitetura hexagonal com Java 21/i,
    );
    expect(suggestionText.closest('ol')).toHaveAttribute('lang', 'pt-BR');
  });
});
