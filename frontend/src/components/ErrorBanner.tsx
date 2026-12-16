import { AlertCircle, RefreshCw, X } from 'lucide-react';
import { ApiError } from '../api/client';

interface ErrorBannerProps {
  error: unknown;
  onRetry?: () => void;
  onDismiss?: () => void;
}

export function ErrorBanner({ error, onRetry, onDismiss }: ErrorBannerProps) {
  if (!error) {
    return null;
  }

  const isApi = error instanceof ApiError;
  const title = isApi ? error.title : 'Wystąpił błąd';
  const detail = isApi
    ? error.detail
    : error instanceof Error
      ? error.message
      : 'Nieznany błąd aplikacji.';
  const status = isApi && error.status > 0 ? error.status : null;
  const fieldErrors = isApi ? error.fieldErrors : undefined;

  return (
    <div className="vf-error-banner" role="alert">
      <div className="vf-error-content">
        <AlertCircle size={18} className="vf-error-icon" />
        <div>
          <p className="vf-error-title">
            <span>{title}</span>
            {status !== null && <span className="vf-badge vf-badge-red">HTTP {status}</span>}
          </p>
          <p className="vf-error-detail">{detail}</p>
          {fieldErrors && Object.keys(fieldErrors).length > 0 && (
            <ul className="vf-error-fields">
              {Object.entries(fieldErrors).map(([field, message]) => (
                <li key={field}>
                  <strong>{field}:</strong> {message}
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>

      <div style={{ display: 'inline-flex', gap: 6, flexShrink: 0 }}>
        {onRetry && (
          <button type="button" className="vf-btn" onClick={onRetry}>
            <RefreshCw size={14} />
            Ponów
          </button>
        )}
        {onDismiss && (
          <button
            type="button"
            className="vf-icon-btn"
            onClick={onDismiss}
            aria-label="Zamknij komunikat błędu"
          >
            <X size={15} />
          </button>
        )}
      </div>
    </div>
  );
}
