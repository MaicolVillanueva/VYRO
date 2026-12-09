document.addEventListener('DOMContentLoaded', () => {
    // 1. Menú lateral en móvil
    const toggleBtn = document.getElementById('sfMenuToggle');
    const sidebar = document.getElementById('sfSidebar');
    const backdrop = document.getElementById('sfBackdrop');

    if (toggleBtn && sidebar && backdrop) {
        const cerrar = () => {
            sidebar.classList.remove('open');
            backdrop.classList.remove('show');
        };
        toggleBtn.addEventListener('click', () => {
            sidebar.classList.toggle('open');
            backdrop.classList.toggle('show');
        });
        backdrop.addEventListener('click', cerrar);
    }

    // 2. Buscador global en vivo sobre las tablas de la pantalla actual
    const filtro = document.getElementById('sfFiltroTabla');
    if (filtro) {
        filtro.addEventListener('input', () => {
            const texto = filtro.value.trim().toLowerCase();
            document.querySelectorAll('main table tbody tr').forEach(fila => {
                if (fila.classList.contains('fila-detalle')) return;
                const contenido = fila.textContent.toLowerCase();
                fila.style.display = contenido.includes(texto) ? '' : 'none';
            });
        });
    }

    // 3. Zoom global de fotos de zapatillas
    const modalEl = document.getElementById('sfModalImagen');
    if (modalEl && window.bootstrap) {
        const modal = new bootstrap.Modal(modalEl);
        const modalImg = document.getElementById('sfModalImagenSrc');
        const modalTit = document.getElementById('sfModalImagenTitulo');

        document.addEventListener('click', (e) => {
            const img = e.target.closest('img[data-zoom], img.sf-thumb');
            if (!img) return;
            modalImg.src = img.src;
            modalTit.textContent = img.getAttribute('alt') || 'Vista de zapatilla';
            modal.show();
        });
    }

    // 4. Desvanecer suavemente alertas de éxito después de 5 segundos
    document.querySelectorAll('.alert-success').forEach(alerta => {
        setTimeout(() => {
            alerta.style.transition = 'opacity 0.4s ease';
            alerta.style.opacity = '0';
            setTimeout(() => alerta.remove(), 400);
        }, 5000);
    });
});