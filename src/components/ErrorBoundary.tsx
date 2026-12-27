import React from 'react';

interface State {
  hasError: boolean;
  message: string;
}

export class ErrorBoundary extends React.Component<{ children: React.ReactNode }, State> {
  state: State = { hasError: false, message: '' };

  static getDerivedStateFromError(error: Error): State {
    return { hasError: true, message: error?.message || 'Unexpected rendering error.' };
  }

  componentDidCatch(error: Error) {
    console.error('ClipFinder ErrorBoundary caught:', error);
  }

  render() {
    if (this.state.hasError) {
      return (
        <div className="cf-app-canvas flex items-center justify-center p-6">
          <div className="cf-card-elevated max-w-md w-full p-6 text-center space-y-4">
            <h1 className="text-xl font-semibold">Something went wrong</h1>
            <p className="text-sm text-[var(--cf-text-2)] break-words">{this.state.message}</p>
            <button
              type="button"
              onClick={() => window.location.reload()}
              className="cf-cta rounded-full px-5 min-h-[44px] text-sm font-semibold cursor-pointer"
            >
              Reload ClipFinder
            </button>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}
