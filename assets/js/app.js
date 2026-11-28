// CodeSnip Vault - Custom JavaScript

document.addEventListener('DOMContentLoaded', () => {
    // 1. Copy to clipboard handler
    document.querySelectorAll('.copy-btn').forEach(button => {
        button.addEventListener('click', async () => {
            const codeToCopy = button.getAttribute('data-code');
            if (!codeToCopy) return;

            try {
                await navigator.clipboard.writeText(codeToCopy);
                const originalText = button.textContent;
                button.textContent = 'Copied! ✓';
                button.classList.replace('btn-outline-light', 'btn-success');

                setTimeout(() => {
                    button.textContent = originalText;
                    button.classList.replace('btn-success', 'btn-outline-light');
                }, 2000);
            } catch (err) {
                console.error('Failed to copy: ', err);
                alert('Could not copy code automatically. Please copy manually.');
            }
        });
    });

    // 2. Fetch (Ajax) Delete with Loading Spinner (Course Requirement)
    document.querySelectorAll('.delete-btn').forEach(button => {
        button.addEventListener('click', async () => {
            const snippetId = button.getAttribute('data-id');
            if (!snippetId) return;

            if (!confirm('Are you sure you want to delete this snippet? This cannot be undone.')) {
                return;
            }

            // Put button into Loading State
            const originalHtml = button.innerHTML;
            button.disabled = true;
            button.innerHTML = '<span class="spinner-border spinner-border-sm me-1" role="status" aria-hidden="true"></span> Deleting...';

            try {
                const response = await fetch('/codesnip-vault/public/delete_snippet.php', {
                    method: 'POST',
                    headers: {
                        'Content-Type': 'application/json'
                    },
                    body: JSON.stringify({ id: snippetId })
                });

                const data = await response.json();

                if (data.success) {
                    // Smoothly fade out and remove the card
                    const card = document.getElementById(`snippet-card-${snippetId}`);
                    if (card) {
                        card.style.transition = 'opacity 0.4s ease, transform 0.4s ease';
                        card.style.opacity = '0';
                        card.style.transform = 'translateY(-10px)';
                        setTimeout(() => {
                            card.remove();
                            // If no snippets left on page, reload to show empty state
                            const remaining = document.querySelectorAll('[id^="snippet-card-"]');
                            if (remaining.length === 0) {
                                window.location.reload();
                            }
                        }, 400);
                    }
                } else {
                    alert(data.message || 'Failed to delete snippet.');
                    button.disabled = false;
                    button.innerHTML = originalHtml;
                }
            } catch (err) {
                console.error('Delete request failed: ', err);
                alert('A network error occurred while deleting.');
                button.disabled = false;
                button.innerHTML = originalHtml;
            }
        });
    });

    // 3. Dark Mode Toggle with Database Persistence (Advanced Feature)
    const themeToggleBtn = document.getElementById('themeToggleBtn');
    const themeIcon = document.getElementById('themeIcon');
    const htmlTag = document.documentElement;

    if (themeToggleBtn) {
        themeToggleBtn.addEventListener('click', async () => {
            const currentTheme = htmlTag.getAttribute('data-bs-theme') || 'light';
            const newTheme = (currentTheme === 'dark') ? 'light' : 'dark';
            const isDarkInt = (newTheme === 'dark') ? 1 : 0;

            // Instantly apply change visually
            htmlTag.setAttribute('data-bs-theme', newTheme);
            themeIcon.textContent = (newTheme === 'dark') ? '☀️ Light' : '🌙 Dark';

            // Persist to database via Fetch
            try {
                await fetch('/codesnip-vault/public/toggle_theme.php', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ dark_mode: isDarkInt })
                });
            } catch (err) {
                console.error('Failed to save theme preference: ', err);
            }
        });
    }

    // 4. Live Search & Filter via JSON API (api/snippets.php) with Debounce
    const liveSearchInput = document.getElementById('liveSearchInput');
    const liveLanguageSelect = document.getElementById('liveLanguageSelect');
    const searchSpinner = document.getElementById('searchSpinner');
    const feedContainer = document.getElementById('snippetFeedContainer');

    let debounceTimer;

    function renderSnippets(snippets) {
        if (!feedContainer) return;

        if (snippets.length === 0) {
            feedContainer.innerHTML = `
                <div class="text-center py-5 border rounded-3 bg-body-tertiary shadow-sm">
                    <div class="display-6 text-muted mb-3">🔍</div>
                    <h4>No matching snippets found</h4>
                    <p class="text-secondary">Try searching for different keywords or clearing language filters.</p>
                </div>
            `;
            return;
        }

        let html = '<div class="row g-4">';
        snippets.forEach(s => {
            const isPublicBadge = (s.is_public == 1)
                ? '<span class="badge bg-success">Shared (Public)</span>'
                : '<span class="badge bg-dark-subtle text-dark">Private</span>';

            let tagsHtml = '';
            if (s.tag_names) {
                s.tag_names.split(',').forEach(t => {
                    const trimmed = t.trim();
                    tagsHtml += `<a href="dashboard.php?tag=${encodeURIComponent(trimmed)}" class="badge bg-info-subtle text-info-emphasis text-decoration-none">#${escapeHtml(trimmed)}</a> `;
                });
            }

            const shareBtn = (s.is_public == 1)
                ? `<a href="toggle_share.php?id=${s.id}" class="btn btn-sm btn-outline-warning">🔒 Revoke Share</a>`
                : `<a href="toggle_share.php?id=${s.id}" class="btn btn-sm btn-outline-success">🔗 Share</a>`;

            const viewLink = (s.is_public == 1 && s.share_token)
                ? `<a href="share.php?token=${encodeURIComponent(s.share_token)}" target="_blank" class="btn btn-sm btn-success">View Public Link ↗</a>`
                : '';

            const dateStr = new Date(s.created_at).toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });

            html += `
                <div class="col-12" id="snippet-card-${s.id}">
                    <div class="card shadow-sm border-0">
                        <div class="card-body">
                            <div class="d-flex justify-content-between align-items-start mb-2 flex-wrap gap-2">
                                <div>
                                    <h4 class="card-title fw-bold mb-1">${escapeHtml(s.title)}</h4>
                                    <div class="d-flex align-items-center gap-2 flex-wrap">
                                        <span class="badge bg-secondary">${escapeHtml(s.language.toUpperCase())}</span>
                                        ${isPublicBadge}
                                        ${tagsHtml}
                                    </div>
                                </div>
                                <div class="text-secondary small">${dateStr}</div>
                            </div>
                            ${s.description ? `<p class="card-text text-muted mb-3">${escapeHtml(s.description)}</p>` : ''}
                            <div class="position-relative mb-3">
                                <pre class="bg-dark text-light p-3 rounded-3 mb-0" style="max-height: 250px; overflow-y: auto;"><code>${escapeHtml(s.code)}</code></pre>
                                <button class="btn btn-sm btn-outline-light position-absolute top-0 end-0 m-2 copy-btn" data-code="${escapeHtml(s.code)}">Copy</button>
                            </div>
                            <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 pt-2 border-top">
                                <div>
                                    <a href="snippet_form.php?id=${s.id}" class="btn btn-sm btn-outline-primary me-2">Edit</a>
                                    <button class="btn btn-sm btn-outline-danger delete-btn me-2" data-id="${s.id}">Delete</button>
                                    ${shareBtn}
                                </div>
                                <div>${viewLink}</div>
                            </div>
                        </div>
                    </div>
                </div>
            `;
        });
        html += '</div>';

        feedContainer.innerHTML = html;
        bindDynamicActions();
    }

    function escapeHtml(text) {
        if (!text) return '';
        const div = document.createElement('div');
        div.textContent = text;
        return div.innerHTML;
    }

    async function performLiveSearch() {
        if (!liveSearchInput) return;
        const query = liveSearchInput.value.trim();
        const lang = liveLanguageSelect ? liveLanguageSelect.value : '';

        // Show loading spinner
        if (searchSpinner) searchSpinner.innerHTML = '<span class="spinner-border spinner-border-sm" role="status"></span>';

        try {
            const url = `/codesnip-vault/api/snippets.php?search=${encodeURIComponent(query)}&language=${encodeURIComponent(lang)}`;
            const res = await fetch(url);
            const data = await res.json();

            if (data.success) {
                renderSnippets(data.snippets);
            }
        } catch (err) {
            console.error('Live search error: ', err);
        } finally {
            if (searchSpinner) searchSpinner.textContent = '🔍';
        }
    }

    function bindDynamicActions() {
        // Rebind copy buttons
        feedContainer.querySelectorAll('.copy-btn').forEach(btn => {
            btn.addEventListener('click', async () => {
                const code = btn.getAttribute('data-code');
                if (code) {
                    await navigator.clipboard.writeText(code);
                    btn.textContent = 'Copied! ✓';
                    setTimeout(() => btn.textContent = 'Copy', 2000);
                }
            });
        });

        // Rebind delete buttons
        feedContainer.querySelectorAll('.delete-btn').forEach(btn => {
            btn.addEventListener('click', async () => {
                const id = btn.getAttribute('data-id');
                if (!id || !confirm('Are you sure you want to delete this snippet?')) return;
                btn.disabled = true;
                btn.innerHTML = '<span class="spinner-border spinner-border-sm"></span> Deleting...';
                const res = await fetch('/codesnip-vault/public/delete_snippet.php', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ id })
                });
                const d = await res.json();
                if (d.success) {
                    document.getElementById(`snippet-card-${id}`)?.remove();
                } else {
                    alert(d.message || 'Error deleting');
                    btn.disabled = false;
                }
            });
        });
    }

    if (liveSearchInput) {
        liveSearchInput.addEventListener('input', () => {
            clearTimeout(debounceTimer);
            debounceTimer = setTimeout(performLiveSearch, 300); // 300ms debounce
        });
    }

    if (liveLanguageSelect) {
        liveLanguageSelect.addEventListener('change', performLiveSearch);
    }
});
