import { describe, expect, it } from 'vitest';
import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/mocks/server';
import { renderWithProviders } from '../../test/test-utils';
import { AppRoutes } from '../../App';

describe('JobsRadarPage', () => {
  it('lists multi-market jobs with scores, badges, and formatted currencies', async () => {
    renderWithProviders(<AppRoutes />, { route: '/' });

    expect(await screen.findByText('Senior Backend Java Engineer')).toBeInTheDocument();
    expect(screen.getByText('Staff Distributed Systems Engineer (LATAM)')).toBeInTheDocument();
    expect(screen.getByText('Platform Engineer (Europe Remote)')).toBeInTheDocument();

    // Verify BRL, USD, and EUR salary formatting
    expect(screen.getByText(/R\$\s*16\.000/)).toBeInTheDocument();
    expect(screen.getByText(/\$6,000/)).toBeInTheDocument();
    expect(screen.getByText(/5\.500/)).toBeInTheDocument();

    // Verify visual score badge aria-label
    expect(screen.getByLabelText('Match 91 de 100 (Alto)')).toBeInTheDocument();
  });

  it('switches quick tabs Todas | Brasil | Internacional and updates active market indicator', async () => {
    const user = userEvent.setup();
    renderWithProviders(<AppRoutes />, { route: '/' });

    expect(await screen.findByText('Senior Backend Java Engineer')).toBeInTheDocument();

    // Switch to Brasil tab
    await user.click(screen.getByRole('tab', { name: /Brasil/i }));
    await waitFor(() => {
      expect(screen.queryByText('Staff Distributed Systems Engineer (LATAM)')).not.toBeInTheDocument();
    });
    expect(screen.getByText('Senior Backend Java Engineer')).toBeInTheDocument();
    expect(screen.getByText('Full-Stack TypeScript Developer')).toBeInTheDocument();
    expect(screen.getByText(/Mercado ativo: Brasil/)).toBeInTheDocument();

    // Switch to Internacional tab
    await user.click(screen.getByRole('tab', { name: /Internacional/i }));
    await waitFor(() => {
      expect(screen.queryByText('Senior Backend Java Engineer')).not.toBeInTheDocument();
    });
    expect(screen.getByText('Staff Distributed Systems Engineer (LATAM)')).toBeInTheDocument();
    expect(screen.getByText('Platform Engineer (Europe Remote)')).toBeInTheDocument();
    expect(screen.getByText(/Mercado ativo: Internacional/)).toBeInTheDocument();
  });

  it('filters by minimum score, contract type, work model, English level, and skill', async () => {
    const user = userEvent.setup();
    renderWithProviders(<AppRoutes />, { route: '/' });

    expect(await screen.findByText('Senior Backend Java Engineer')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Score mínimo'), '85');
    await waitFor(() => {
      expect(screen.queryByText('Full-Stack TypeScript Developer')).not.toBeInTheDocument();
      expect(screen.queryByText('Platform Engineer (Europe Remote)')).not.toBeInTheDocument();
    });
    expect(screen.getByText('Senior Backend Java Engineer')).toBeInTheDocument();
    expect(screen.getByText('Staff Distributed Systems Engineer (LATAM)')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Regime de contratação'), 'CONTRACTOR_B2B');
    await waitFor(() => {
      expect(screen.queryByText('Senior Backend Java Engineer')).not.toBeInTheDocument();
    });
    expect(screen.getByText('Staff Distributed Systems Engineer (LATAM)')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Inglês exigido'), 'B2');
    await user.type(screen.getByLabelText('Skill específica'), 'AWS');
    expect(await screen.findByText('Staff Distributed Systems Engineer (LATAM)')).toBeInTheDocument();
  });

  it('saves a job to Kanban directly from the JobCard', async () => {
    const user = userEvent.setup();
    renderWithProviders(<AppRoutes />, { route: '/' });

    expect(await screen.findByText('Senior Backend Java Engineer')).toBeInTheDocument();

    const saveButtons = screen.getAllByRole('button', { name: 'Salvar no Kanban' });
    expect(saveButtons.length).toBeGreaterThan(0);

    await user.click(saveButtons[0]!);

    expect(
      await screen.findByText('Vaga salva na coluna Saved do Pipeline Kanban.'),
    ).toBeInTheDocument();
  });

  it('shows empty state when no jobs match filters and resets cleanly', async () => {
    const user = userEvent.setup();
    renderWithProviders(<AppRoutes />, { route: '/' });

    expect(await screen.findByText('Senior Backend Java Engineer')).toBeInTheDocument();

    await user.type(screen.getByLabelText('Skill específica'), 'COBOL-Inexistente');

    expect(
      await screen.findByText('Nenhuma vaga encontrada com estes filtros'),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Limpar todos os filtros/i }));

    expect(await screen.findByText('Senior Backend Java Engineer')).toBeInTheDocument();
  });

  it('shows RFC 7807 error state and recovers on retry', async () => {
    const user = userEvent.setup();
    server.use(
      http.get(
        'http://localhost:8080/api/v1/jobs',
        () =>
          HttpResponse.json(
            {
              title: 'Internal Server Error',
              status: 500,
              detail: 'Serviço de vagas temporariamente indisponível',
            },
            { status: 500 },
          ),
        { once: true },
      ),
    );

    renderWithProviders(<AppRoutes />, { route: '/' });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Serviço de vagas temporariamente indisponível',
    );

    await user.click(screen.getByRole('button', { name: /Tentar novamente/i }));

    expect(await screen.findByText('Senior Backend Java Engineer')).toBeInTheDocument();
  });
});
