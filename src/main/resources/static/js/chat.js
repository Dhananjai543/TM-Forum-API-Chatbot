(() => {
    const form = document.getElementById('ask');
    const messages = document.getElementById('messages');
    const textarea = form.querySelector('textarea');

    const scrollDown = () => { messages.scrollTop = messages.scrollHeight; };

    const append = (templateId, fill) => {
        const node = document.getElementById(templateId).content.firstElementChild.cloneNode(true);
        fill(node);
        messages.appendChild(node);
        scrollDown();
    };

    const showError = (message, hint) => append('error-template', node => {
        node.querySelector('.err-msg').textContent = message;
        node.querySelector('.err-hint').textContent = hint;
    });

    form.addEventListener('htmx:beforeRequest', event => {
        const question = textarea.value.trim();
        if (!question) {
            event.preventDefault();
            textarea.focus();
            return;
        }
        document.getElementById('empty-state')?.remove();
        append('user-template', node => { node.querySelector('.bubble').textContent = question; });
    });

    form.addEventListener('htmx:afterRequest', event => {
        if (event.detail.successful) {
            textarea.value = '';
        }
        textarea.focus();
    });

    form.addEventListener('htmx:sendError', () =>
        showError("Can't reach the server.", 'Check that the application is running, then send again.'));

    form.addEventListener('htmx:responseError', event =>
        showError(`The server returned an error (${event.detail.xhr.status}).`, 'Try again in a moment.'));

    document.body.addEventListener('htmx:afterSwap', scrollDown);

    textarea.addEventListener('keydown', event => {
        if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
            event.preventDefault();
            form.requestSubmit();
        }
    });

    document.querySelectorAll('.example').forEach(button =>
        button.addEventListener('click', () => {
            textarea.value = button.dataset.question;
            form.requestSubmit();
        }));

    textarea.focus();
})();
