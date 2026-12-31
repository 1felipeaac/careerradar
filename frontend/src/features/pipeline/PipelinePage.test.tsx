import { describe, expect, it } from 'vitest';
import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/mocks/server';
import { renderWithProviders } from '../../test/test-utils';
import { AppRoutes } from '../../App';

describe('PipelinePage (Kanban)', () => {
  it('renders all five Kanban columns and moves a card optimistically between columns', async () => {
    const user = userEvent.setup();
    renderWithProviders(<AppRoutes />, { route: '/pipeline' });

    const savedCol = await screen.findByTestId('kanban-column-SAVED');
    const appliedCol = screen.getByTestId('kanban-column-APPLIED');
    const interviewCol = screen.getByTestId('kanban-column-INTERVIEW');
    const offerCol = screen.getByTestId('kanban-column-OFFER');
    const rejectedCol = screen.getByTestId('kanban-column-REJECTED');

    expect(savedCol).toBeInTheDocument();
    expect(appliedCol).toBeInTheDocument();
    expect(interviewCol).toBeInTheDocument();
    expect(offerCol).toBeInTheDocument();
    expect(rejectedCol).toBeInTheDocument();

    expect(within(savedCol).getByText('Full-Stack TypeScript Developer')).toBeInTheDocument();
    expect(within(appliedCol).getByText('Platform Engineer (Europe Remote)')).toBeInTheDocument();

    // Move card from SAVED to INTERVIEW
    const statusSelect = within(savedCol).getByLabelText(
      'Mover Full-Stack TypeScript Developer para etapa',
    );
    await user.selectOptions(statusSelect, 'INTERVIEW');

    await waitFor(() => {
      expect(within(interviewCol).getByText('Full-Stack TypeScript Developer')).toBeInTheDocument();
    });
    expect(within(savedCol).queryByText('Full-Stack TypeScript Developer')).not.toBeInTheDocument();
    expect(await screen.findByText('Candidatura movida para Interview.')).toBeInTheDocument();
  });

  it('rolls back optimistic Kanban move and shows an error alert if PATCH fails', async () => {
    const user = userEvent.setup();
    server.use(
      http.patch('http://localhost:8080/api/v1/applications/:id', () =>
        HttpResponse.json(
          {
            title: 'Internal Server Error',
            status: 500,
            detail: 'Falha ao persistir transição de status',
          },
          { status: 500 },
        ),
      ),
    );

    renderWithProviders(<AppRoutes />, { route: '/pipeline' });

    const savedCol = await screen.findByTestId('kanban-column-SAVED');
    const statusSelect = within(savedCol).getByLabelText(
      'Mover Full-Stack TypeScript Developer para etapa',
    );

    await user.selectOptions(statusSelect, 'OFFER');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Falha ao persistir transição de status',
    );

    // Rolled back to SAVED column
    await waitFor(() => {
      expect(within(savedCol).getByText('Full-Stack TypeScript Developer')).toBeInTheDocument();
    });
  });

  it('opens the notes modal and saves updated notes', async () => {
    const user = userEvent.setup();
    renderWithProviders(<AppRoutes />, { route: '/pipeline' });

    const savedCol = await screen.findByTestId('kanban-column-SAVED');
    const notesBtn = within(savedCol).getByRole('button', {
      name: 'Editar notas de Full-Stack TypeScript Developer',
    });

    await user.click(notesBtn);

    const dialog = await screen.findByRole('dialog');
    const textarea = within(dialog).getByLabelText('Notas, contatos e feedbacks de entrevista');
    await user.clear(textarea);
    await user.type(textarea, 'Entrevista técnica agendada para sexta às 14h.');

    await user.click(within(dialog).getByRole('button', { name: 'Salvar notas' }));

    expect(
      await screen.findByText('Entrevista técnica agendada para sexta às 14h.'),
    ).toBeInTheDocument();
  });
});
