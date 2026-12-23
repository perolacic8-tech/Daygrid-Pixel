// The text editor of the notes, Tiptap, made into one file for the browser with "npm run editor".
import { Editor } from '@tiptap/core';
import StarterKit from '@tiptap/starter-kit';
import { TaskItem, TaskList } from '@tiptap/extension-list';
import { Details, DetailsContent, DetailsSummary } from '@tiptap/extension-details';
import { Placeholder } from '@tiptap/extensions';

export const makeEditor = (options) => new Editor({
  extensions: [
    StarterKit.configure({ heading: { levels: [1, 2, 3] }, link: { openOnClick: false, autolink: true, HTMLAttributes: { rel: 'noopener noreferrer', target: '_blank' } } }),
    TaskList, TaskItem.configure({ nested: true }),
    Details.configure({ persist: true }), DetailsSummary, DetailsContent,
    Placeholder.configure({
      includeChildren: true,
      placeholder: ({ node }) => (node.type.name === 'heading' ? 'Heading' : node.type.name === 'detailsSummary' ? 'Toggle' : 'Write something, or type / for more'),
    }),
  ],
  ...options,
});
