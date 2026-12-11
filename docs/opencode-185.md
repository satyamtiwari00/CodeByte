# OpenCode comparison backlog (185 checkpoints)

This is the requested historical checklist, not an official upstream feature count or a claim of Android parity. Some checkpoints overlap. Check current upstream documentation before implementing a checkpoint; terminal/desktop and server-only behavior may need a different Android equivalent. For audited statuses and evidence, see [compatibility.md](compatibility.md).

- **#34:** In-project transcript fork (v0.12) and fork before a selected message (v0.15). The original stays unchanged; no file snapshot or draft/attachment copy.
- **#52 (v0.13):** Root `AGENTS.md` is included as model context, with legacy root `SKILL.md` retained. Nested directory overrides are not supported.
- Untagged checkpoints below are tracking entries, not verification results.

1. **Terminal interface (TUI)** में OpenCode चलाना।
2. **Desktop app** के माध्यम से काम करना।
3. **Mobile app** से supported workflows और sessions इस्तेमाल करना।
4. अपने software में **SDK** के माध्यम से OpenCode जोड़ना।
5. एक ही project पर अलग-अलग sessions शुरू करना।
6. एक साथ कई agents या sessions पर काम करना।
7. Desktop में integrated terminal का उपयोग।
8. अलग-अलग projects और directories के साथ काम करना।
9. अलग-अलग LLM providers connect करना।
10. OpenRouter जैसे provider से कई models चुनना।
11. OpenAI-compatible API provider जोड़ना।
12. Provider की API key या supported authentication method इस्तेमाल करना।
13. Models की सूची से model चुनना, ताकि ID याद न रखनी पड़े।
14. Current session के लिए अलग model चुनना।
15. नए sessions के लिए default model सेट करना।
16. किसी एक CLI run के लिए अलग model चुनना।
17. अलग agent को अलग model देना।
18. Custom command के लिए अलग model चुनना।
19. Supported models में reasoning variants, जैसे `high`, चुनना।
20. Provider की उपलब्धता के आधार पर model दिखाना।
21. Local models के लिए Ollama का उपयोग।
22. LM Studio और vLLM जैसे local servers से model discovery।
23. Custom provider base URL configure करना।
24. Model की vision, context और tool-use capabilities उपलब्ध metadata के अनुसार पहचानना।
25. Supported local models की सूची background में refresh करना।
26. Natural language में coding task देना।
27. AI से code के बारे में सवाल पूछना।
28. Existing code समझाना।
29. Conversation history के साथ काम करना।
30. अलग काम के लिए अलग session बनाना।
31. एक project में कई parallel sessions चलाना।
32. Session का नाम बदलना।
33. Session को दूसरी project directory में move करना।
34. Session fork करके नई दिशा में काम करना।
35. Desktop में session archive करना।
36. Session को link के माध्यम से share करना।
37. `/undo` से हाल के बदलाव और conversation को पीछे ले जाना।
38. Redo के माध्यम से undo किया गया काम वापस लाना।
39. Desktop में session search और command palette।
40. Session links से किसी खास session को खोलना।
41. Project की files पढ़ना।
42. Directory की files देखना।
43. बड़ी file को line range के हिसाब से पढ़ना।
44. File names और paths से files ढूँढना।
45. Code में text या regular expression से search करना।
46. नई file लिखना।
47. Existing file edit करना।
48. कई बदलाव patch के रूप में लागू करना।
49. Project के बाहर की directories को permissions के साथ उपयोग करना।
50. Named **references** के रूप में दूसरी directories जोड़ना।
51. किसी दूसरे Git repository को supporting reference बनाना।
52. Project instructions के लिए `AGENTS.md` पढ़ना।
53. अतिरिक्त instruction files और file patterns configure करना।
54. Supported setup में HTTP(S) instruction sources देना।
55. Project context के आधार पर जवाब और changes देना।
56. Bug ढूँढने के लिए code search करना।
57. Existing code में बदलाव करना।
58. नई functionality के लिए files बनाना।
59. Terminal में shell commands चलाना।
60. Tests चलाना।
61. Build commands चलाना।
62. किसी command के लिए working directory तय करना।
63. Command timeout configure करना।
64. Development server जैसे process को background में चलाना।
65. Background process पूरा होने पर notification देना।
66. लंबे command output को छोटा करके दिखाना, जबकि पूरा output managed file में रखना।
67. Agent को task देने पर tools का चुनाव करने देना।
68. JavaScript वाले **Code Mode** में कई tool calls को combine करना।
69. Independent tool calls को parallel में चलाना।
70. Prompt के साथ image attach करना।
71. Supported files को context में देना।
72. PNG, JPEG, GIF और WebP जैसे supported image formats पढ़ना।
73. Supported flow में PDF पढ़ना।
74. Desktop composer में image paste करना।
75. Attachments को `@` mention से refer करना।
76. Attachment का thumbnail देखना।
77. Supported image model से image generate करना।
78. Image को reference के रूप में देकर edit करना।
79. Image model का default configure करना।
80. Generated image को निर्धारित path पर save करना।
81. Main या **primary agent** से काम करना।
82. **Build agent** से implementation कराना।
83. **Plan agent** से काम का plan बनवाना।
84. Research या दूसरे काम के लिए subagent चलाना।
85. Custom agent बनाना।
86. Custom agent को अपना नाम और description देना।
87. Agent को अलग system instructions देना।
88. Agent को अलग model देना।
89. Agent के लिए model variant सेट करना।
90. Agent के लिए tools और permissions सीमित करना।
91. Agent को primary, subagent या दोनों रूपों में configure करना।
92. Subagent को अलग child session में background में चलाना।
93. Subagent के परिणाम parent session को भेजना।
94. उसी child session में follow-up काम देना।
95. Parent agent को तय करना कि वह कौन-से subagents चला सकता है।
96. Local MCP server जोड़ना।
97. Remote MCP server जोड़ना।
98. Local server को **stdio** के माध्यम से चलाना।
99. Remote server से connect करना।
100. MCP tools की list agent को उपलब्ध कराना।
101. MCP resources की list देखना और resource पढ़ना।
102. MCP server instructions को agent context में जोड़ना।
103. Supported MCP prompts का उपयोग।
104. Remote MCP server के लिए OAuth authentication।
105. Server के tools के लिए permission rules।
106. MCP server enable या disable करना।
107. किसी server के tools को Code Mode में इस्तेमाल करना।
108. जरूरत पर server के tools सीधे model को उपलब्ध कराना।
109. MCP server के input request को form या link के रूप में दिखाना।
110. MCP calls के साथ session metadata भेजना।
111. Project-specific या global MCP configuration रखना।
112. Plugin के माध्यम से OpenCode का व्यवहार बढ़ाना।
113. Plugin को events पर प्रतिक्रिया देने के लिए बनाना।
114. Plugin के माध्यम से custom logic और tools जोड़ना।
115. Server-side plugins का उपयोग।
116. TUI के लिए plugin बनाना।
117. Desktop GUI में plugin से panels या settings जोड़ना।
118. Package plugins के updates check करना।
119. Supported plugins update करना।
120. `SKILL.md` के रूप में reusable skill बनाना।
121. जरूरत के समय skill की instructions और bundled resources लोड करना।
122. Agent को किसी खास काम के लिए skill इस्तेमाल करने देना।
123. अपनी जरूरत के slash commands बनाना।
124. Command को reusable prompt template देना।
125. Custom command के लिए agent और model तय करना।
126. Plugins, skills और MCP के लिए अनुमति या रोक लगाना।
127. किसी action को **allow**, **ask** या **deny** करना।
128. File पढ़ने की permission नियंत्रित करना।
129. File लिखने और edit करने की permission नियंत्रित करना।
130. Shell commands के लिए अनुमति तय करना।
131. Project के बाहर की directory access नियंत्रित करना।
132. Web fetch और web search की permissions तय करना।
133. Image generation permission नियंत्रित करना।
134. Subagent चलाने की permission नियंत्रित करना।
135. Skills की permission नियंत्रित करना।
136. अलग MCP tool के लिए permission लगाना।
137. Paths, commands और दूसरे resources के लिए अलग rules बनाना।
138. Wildcards का उपयोग करके broad rules बनाना।
139. Broad rules के बाद अधिक विशेष exceptions रखना।
140. Policies के माध्यम से providers, plugins, MCP और skills पर सीमाएँ लगाना।
141. किसी स्थिति में user से question और choices पूछना।
142. किसी URL की text, HTML या Markdown content fetch करना।
143. Supported search integration से web search करना।
144. Desktop से जुड़े browser में tab खोलना।
145. Browser page पर navigate करना।
146. Page snapshot लेना।
147. Page में search करना।
148. Buttons पर click और forms में input करना।
149. Screenshots लेना।
150. Browser console और network activity देखना।
151. Performance trace और Lighthouse audit जैसे browser tools इस्तेमाल करना।
152. Project के लिए Git worktree बनाना।
153. OpenCode द्वारा बनाए गए worktrees की list देखना।
154. किसी worktree में session move करना।
155. Worktree हटाना।
156. जरूरत होने पर uncommitted changes के साथ force removal का विकल्प।
157. अलग sessions से अलग worktrees में काम करने की व्यवस्था।
158. Git-backed project में changes पर काम करना और shell के माध्यम से Git commands चलाना।
159. `opencode.json` या `opencode.jsonc` के माध्यम से configuration।
160. Project के लिए settings रखना।
161. Providers, agents, commands, MCP और instructions configure करना।
162. File बदलने के बाद formatter चलाना।
163. Built-in formatters enable करना।
164. Custom formatter command जोड़ना।
165. File extension के आधार पर formatter चुनना।
166. Formatter के environment variables तय करना।
167. किसी formatter को disable करना।
168. एक formatter fail होने पर दूसरे matching formatter को आजमाना।
169. TUI में display और व्यवहार से जुड़े settings।
170. TUI में permission prompts या automatic acceptance का व्यवहार configure करना।
171. Search करके provider या model चुनना।
172. Selected model को session तक सीमित रखना।
173. Model चुनने से हमेशा global configuration न बदलना।
174. Prompt में attachment के नाम का mention करना।
175. User से multiple-choice सवाल पूछना।
176. Question में free-text जवाब देना।
177. Running work को रोकना।
178. बड़े tool outputs को truncate करके संभालना।
179. Background jobs के खत्म होने पर notification।
180. Mobile में supported push notifications।
181. Desktop में pinned tabs और session-related commands।
182. अलग agent के लिए अलग permissions और instructions।
183. Model के हिसाब से capability metadata पढ़ना।
184. किसी provider से कई models उपलब्ध होने पर session के हिसाब से चुनाव।
185. Skills, references और instructions को अलग-अलग context sources के रूप में उपयोग करना।
