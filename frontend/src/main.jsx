import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import App from './App.jsx';
import './styles.css';

// Opening or refreshing the site on the staff login page (an old tab, or the browser completing
// the address) starts at the public home page instead. Staff can bookmark /staff to go straight there.
if (window.location.pathname.replace(/\/+$/, '') === '/staff/login') {
  window.history.replaceState(null, '', '/');
}

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <BrowserRouter>
      <App />
    </BrowserRouter>
  </React.StrictMode>
);
