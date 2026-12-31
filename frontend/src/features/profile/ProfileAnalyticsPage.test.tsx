import { describe, expect, it } from 'vitest';
import { fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { renderWithProviders } from '../../test/test-utils';
import { AppRoutes } from '../../App';

describe('ProfileAnalyticsPage', () => {
  it('renders Recharts analytics panels and market summary metrics', async () => {
    renderWithProviders(<AppRoutes />, { route: '/profile' });

    expect(await screen.findByText('Analytics Multi-Mercado')).toBeInTheDocument();
    expect(screen.getByText('Vagas BR vs Internacional')).toBeInTheDocument();
    expect(screen.getByText('Funil de Candidaturas')).toBeInTheDocument();
    expect(screen.getByText('Top Skills Faltantes')).toBeInTheDocument();
    expect(screen.getByTestId('chart-market-comparison')).toBeInTheDocument();
    expect(screen.getByTestId('chart-kanban-funnel')).toBeInTheDocument();
    expect(screen.getByTestId('chart-missing-skills')).toBeInTheDocument();
  });

  it('validates form fields with Zod and saves updated BR & International criteria', async () => {
    const user = userEvent.setup();
    renderWithProviders(<AppRoutes />, { route: '/profile' });

    const emailInput = await screen.findByLabelText(/E-mail/i);
    await user.clear(emailInput);
    await user.type(emailInput, 'email-invalido');

    await user.click(screen.getByRole('button', { name: 'Salvar critérios' }));

    expect(await screen.findByText('Informe um endereço de e-mail válido')).toBeInTheDocument();

    // Fix email and update USD floor
    await user.clear(emailInput);
    await user.type(emailInput, 'dev@careerradar.dev');

    const usdInput = screen.getByLabelText(/Salário mínimo Internacional/i);
    await user.clear(usdInput);
    await user.type(usdInput, '6500');

    await user.click(screen.getByRole('button', { name: 'Salvar critérios' }));

    expect(
      await screen.findByText('Perfil e critérios de matching salvos com sucesso.'),
    ).toBeInTheDocument();
  });

  it('rejects non-PDF resume files and uploads valid PDF files', async () => {
    renderWithProviders(<AppRoutes />, { route: '/profile' });

    const fileInput = await screen.findByLabelText<HTMLInputElement>(/Enviar CV \(PDF\)/i);

    const invalidFile = new File(['hello world'], 'curriculo.txt', { type: 'text/plain' });
    fireEvent.change(fileInput, { target: { files: [invalidFile] } });

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Envie apenas arquivos em formato PDF (.pdf).',
    );

    const validPdf = new File(['%PDF-1.7 mock pdf'], 'cv-2026.pdf', { type: 'application/pdf' });
    fireEvent.change(fileInput, { target: { files: [validPdf] } });

    await waitFor(() => {
      expect(screen.getByText('cv-2026.pdf')).toBeInTheDocument();
    });
  });
});
