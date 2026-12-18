# ComfyUI workflow contract

Set `COMFYUI_URL`, e.g. `http://192.168.1.20:8188`, to a reachable ComfyUI instance.
Provide an API-format workflow JSON file path in the job's `comfyui_workflow` field.

Use literal placeholders in the workflow JSON:
- `{{PROMPT}}` in the positive text-encoder node input
- `{{NEGATIVE_PROMPT}}` in the negative text-encoder node input
- `{{SEED}}` in a seed input
- `{{REFERENCE_IMAGE}}` in a LoadImage node's `image` input

Upload a clear character reference to ComfyUI via job `assets.character_reference` (path accessible to backend).
The video workflow must emit an MP4/WebM/GIF output node in ComfyUI history. Workflow node structure varies by model; supply a tested API-format workflow for the chosen video model. For best identity consistency, use a video workflow that accepts reference-image conditioning (IPAdapter/character reference/subject reference).
