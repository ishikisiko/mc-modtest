// The preview index owns navigation order. The technique directory owns the data
// for each move, including its active cast and any alternate left-click sequence.
export class PreviewGallery {
    constructor(root, catalogue, artLink) {
        this.root = root;
        this.catalogue = catalogue;
        this.artLink = artLink;
        this.entries = new Map(catalogue.techniques.filter(row => row.preview).map(row => [row.id, row]));
        root.replaceChildren(document.getElementById('preview-template').content.cloneNode(true));
        this.groupSelect = this.find('group');
        this.routeBar = this.find('routes');
        this.chooser = this.find('select');
        this.steps = this.find('steps');
        const groups = catalogue.preview_groups;
        this.groupSelect.hidden = groups.length === 1;
        this.find('title').hidden = !this.groupSelect.hidden;
        this.groupSelect.replaceChildren(...groups.map(group => new Option(group.name, group.id)));
        this.groupSelect.onchange = () => this.chooseGroup(groups[this.groupSelect.selectedIndex]);
        this.chooser.onchange = () => this.select(this.chooser.value);
        this.player = new ElementalPlayer(this.find('stage'), catalogue.preview_rules, () => this.describe());
        this.find('back').onclick = () => this.player.stepGallery(-1);
        this.find('next').onclick = () => this.player.stepGallery(1);
        this.player.onPhaseChange = index => this.highlight(index);
        this.find('direction').ontoggle = () => this.highlight(this.player.phaseIndex);
    }

    find(id) {
        return this.root.querySelector('#preview-' + id);
    }

    open(params) {
        const entry = this.entries.get(params.get('id'));
        const groups = this.catalogue.preview_groups;
        const groupId = entry?.group || params.get('category') || 'elemental';
        const group = groups.find(row => row.id === groupId) || groups[0];
        const route = entry?.route || params.get('element') || params.get('route');
        this.chooseGroup(group, route, entry?.id, params.get('mode') === 'cast' ? 'cast' : 'combo');
    }

    chooseGroup(group, route, id, mode) {
        this.groupSelect.value = group.id;
        this.find('title').textContent = group.name;
        this.routeBar.replaceChildren(...group.routes.map(section => {
            const button = document.createElement('button');
            button.type = 'button';
            button.dataset.element = section.id;
            button.textContent = section.name;
            const count = document.createElement('span');
            count.textContent = section.ids.length;
            button.append(count);
            button.onclick = () => this.chooseRoute(section);
            return button;
        }));
        this.chooseRoute(group.routes.find(section => section.id === route)
            || group.routes.find(section => section.id === group.default_route), id, mode);
    }

    chooseRoute(section, id, mode) {
        for (const button of this.routeBar.children) {
            button.setAttribute('aria-pressed', String(button.dataset.element === section.id));
        }
        this.root.dataset.element = section.id;
        const rows = section.ids.map(key => this.entries.get(key));
        this.find('back').disabled = this.find('next').disabled = rows.length === 1;
        this.chooser.replaceChildren();
        let realm;
        for (const row of rows) {
            if (!realm || realm.label !== row.realm) {
                realm = document.createElement('optgroup');
                realm.label = row.realm;
                this.chooser.append(realm);
            }
            realm.append(new Option(row.name, row.id));
        }
        this.player.setGallery(rows, key => this.select(key));
        this.select(id || section.featured, mode, !id);
    }

    select(id, mode, poster) {
        this.chooser.value = id;
        this.player.show(this.entries.get(id), mode, poster);
        this.describe();
    }

    describe() {
        const {entry, mode, phases, phaseIndex} = this.player;
        const combo = mode === 'combo';
        const grade = this.find('grade');
        grade.textContent = this.catalogue.grades[entry.grade];
        grade.dataset.grade = entry.grade;
        this.find('realm').textContent = entry.realm;
        this.find('kind').textContent = entry.combo ? (combo ? '左键连招' : '主动施放')
            : this.catalogue.elemental_kinds[entry.kind] || entry.effect.name;
        this.find('description').textContent = combo ? entry.combo.description : entry.effect.note;
        this.find('direction').hidden = !entry.preview.action && !entry.preview.visual;
        this.find('action').textContent = entry.preview.action || '';
        this.find('visual').textContent = entry.preview.visual || '';
        this.find('details').href = this.artLink(entry, mode, 'techniques');
        history.replaceState(null, '', this.artLink(entry, mode));

        this.steps.replaceChildren(...phases.map((phase, index) => {
            const button = document.createElement('button');
            button.type = 'button';
            button.textContent = phase.label;
            const time = document.createElement('span');
            time.textContent = phase.at.toFixed(2) + ' 秒';
            button.append(time);
            button.onclick = () => this.player.seekPhase(index);
            return button;
        }));
        this.steps.scrollTop = 0;
        this.highlight(phaseIndex);
    }

    highlight(index) {
        const current = this.steps.children[index];
        if (!current) return;
        this.steps.querySelector('[aria-current]')?.removeAttribute('aria-current');
        current.setAttribute('aria-current', 'step');
        if (this.steps.matches(':hover, :focus-within')) return;
        const top = current.offsetTop;
        const bottom = top + current.offsetHeight;
        if (top < this.steps.scrollTop) this.steps.scrollTop = top;
        if (bottom > this.steps.scrollTop + this.steps.clientHeight) {
            this.steps.scrollTop = bottom - this.steps.clientHeight;
        }
    }

    destroy() {
        this.player.destroy();
        this.root.replaceChildren();
    }
}
