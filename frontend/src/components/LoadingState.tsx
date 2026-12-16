import { Loader2 } from 'lucide-react';

interface LoadingStateProps {
  message?: string;
}

export function LoadingState({ message = 'Ładowanie danych...' }: LoadingStateProps) {
  return (
    <div className="vf-loading-card" role="status" aria-live="polite">
      <Loader2 size={26} className="vf-spinner" />
      <span>{message}</span>
    </div>
  );
}
