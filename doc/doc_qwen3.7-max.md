## 历史实现参考

本文记录 Tortoise 早期单一 DashScope 集成的模型与提示词约定。当前项目使用 `ModelGateway` 的 OpenAI 兼容接口，本文 Java SDK 示例不是当前实现，也不代表当前代码的默认模型分配。

- 默认视觉模型为 `qwen4-max`，也可选择 `qwen3.6-flash` 或 `qwen3.7-plus`。
- 深度分析模型只保留 `qwen3.7-max`。
- 单阶段模式使用所选视觉模型，通过 DashScope `MultiModalConversation` 直接读取图片、理解题面并求解。
- 两阶段模式的第一阶段由所选视觉模型识别文字、公式和图表，再提取题面和已知条件，供第二阶段解题。
- 两阶段模式：第二阶段 Reasoning Solver 把第一阶段的结构化纯文本题面交给 `qwen3.7-max`，通过 DashScope `Generation` 做深度推理并输出最终答案。
- `qwen3.7-max` 在当前项目中不接收图片输入，只接收第一阶段输出的文本、可选知识库文本和系统提示词。
- 最终答案统一协议：

```text
<|FINAL_ANSWER_START|>
答案内容
<|FINAL_ANSWER_END|>
```

- 最终答案标签必须独占一行，标签外禁止输出内容；最终答案禁止 Markdown、代码块和 LaTeX，数学表达尽量使用 Unicode 符号。
- 图片黑屏、OCR 失败、无法识别题目或无有效信息时，输出空答案协议。

## Qwen3.7 Max 官方示例

Qwen3.7系列中规模最大、综合能力最强的Max模型，当前开放纯文本模型能力供体验。Qwen3.7是面向智能体时代的新一代旗舰模型，核心优势在于智能体能力的广度与深度：在编程、办公与生产力、长周期自主执行方面均能出色胜任各项任务。


import java.util.Arrays;
import java.lang.System;
import com.alibaba.dashscope.aigc.generation.Generation;
import com.alibaba.dashscope.aigc.generation.GenerationParam;
import com.alibaba.dashscope.aigc.generation.GenerationResult;
import com.alibaba.dashscope.common.Message;
import com.alibaba.dashscope.common.Role;
import com.alibaba.dashscope.exception.ApiException;
import com.alibaba.dashscope.exception.InputRequiredException;
import com.alibaba.dashscope.exception.NoApiKeyException;
import com.alibaba.dashscope.utils.Constants;

public class Main {
    static {
        Constants.baseHttpApiUrl="https://dashscope.aliyuncs.com/api/v1";
    }
    public static GenerationResult callWithMessage() throws ApiException, NoApiKeyException, InputRequiredException {
        Generation gen = new Generation();
        Message systemMsg = Message.builder()
                .role(Role.SYSTEM.getValue())
                .content("You are a helpful assistant.")
                .build();
        Message userMsg = Message.builder()
                .role(Role.USER.getValue())
                .content("你是谁？")
                .build();
        GenerationParam param = GenerationParam.builder()
                // 若没有配置环境变量，请用百炼API Key将下行替换为：.apiKey("sk-xxx")
                .apiKey(System.getenv("DASHSCOPE_API_KEY"))
                .model("qwen3.7-max")
                .messages(Arrays.asList(systemMsg, userMsg))
                .resultFormat(GenerationParam.ResultFormat.MESSAGE)
                .enableThinking(true)
                .build();
        return gen.call(param);
    }
    public static void main(String[] args) {
        try {
            GenerationResult result = callWithMessage();
            System.out.println("====================思考过程====================");
            System.out.println(result.getOutput().getChoices().get(0).getMessage().getReasoningContent());
            System.out.println("\n====================完整回复====================");
            System.out.println(result.getOutput().getChoices().get(0).getMessage().getContent());
        } catch (ApiException | NoApiKeyException | InputRequiredException e) {
            System.err.println("错误信息："+e.getMessage());
        }
    }
}
