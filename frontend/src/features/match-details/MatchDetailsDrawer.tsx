import { ModalDialog } from '../../components/ui/ModalDialog';
import { MatchDetailsContent } from './MatchDetailsContent';

interface MatchDetailsDrawerProps {
  jobId: string | null;
  onClose: () => void;
}

export function MatchDetailsDrawer({ jobId, onClose }: MatchDetailsDrawerProps) {
  return (
    <ModalDialog
      open={jobId !== null}
      onClose={onClose}
      title="Detalhes do Match"
      subtitle="Análise multi-mercado, lacunas de skills e sugestões de CV"
      variant="drawer"
    >
      {jobId ? <MatchDetailsContent jobId={jobId} /> : null}
    </ModalDialog>
  );
}
