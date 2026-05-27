import { useState } from 'react';
import { useNavigate, useSearchParams } from 'umi';
import { Form, Input, Button, Card, Typography, message } from 'antd';
import {
  UserOutlined,
  LockOutlined,
  RocketOutlined,
} from '@ant-design/icons';
import { login, refreshAccessToken, isAuthenticated } from '@/services/auth';

const { Title, Text } = Typography;

/**
 * 登录页面。
 *
 * 设计要点：
 * - 全屏渐变背景，与 demo 视觉呼应
 * - 玻璃质感卡片 + 大圆角
 * - layout: false 路由，不显示侧边菜单
 * - 已经在会话中的用户自动跳转目标页
 */
export default function LoginPage() {
  const [loading, setLoading] = useState(false);
  const [initializing, setInitializing] = useState(true);
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();

  // 挂载时尝试恢复已有会话
  useState(() => {
    (async () => {
      if (!isAuthenticated()) {
        const ok = await refreshAccessToken();
        if (ok) {
          const redirect = searchParams.get('redirect') || '/release-studio';
          navigate(redirect, { replace: true });
          return;
        }
      } else {
        const redirect = searchParams.get('redirect') || '/release-studio';
        navigate(redirect, { replace: true });
        return;
      }
      setInitializing(false);
    })();
  });

  const onFinish = async (values: { username: string; password: string }) => {
    setLoading(true);
    try {
      await login(values);
      message.success('欢迎回来');
      const redirect = searchParams.get('redirect') || '/release-studio';
      navigate(redirect, { replace: true });
    } catch (err: any) {
      message.error(err.message || '登录失败，请检查用户名和密码');
    } finally {
      setLoading(false);
    }
  };

  if (initializing && !isAuthenticated()) {
    return (
      <div className="login-bg">
        <Card className="login-card" bordered={false}>
          <div style={{ textAlign: 'center', padding: '48px 0' }}>
            <RocketOutlined style={{ fontSize: 36, color: '#1677ff' }} />
            <p style={{ marginTop: 16, color: '#999' }}>正在验证会话...</p>
          </div>
        </Card>
      </div>
    );
  }

  return (
    <div className="login-bg">
      <Card className="login-card" bordered={false}>
        <div className="login-header">
          <RocketOutlined className="login-logo" />
          <Title level={3} style={{ marginBottom: 4 }}>
            SeiBox 开发者门户
          </Title>
          <Text type="secondary">使用 SeiBox 账号登录</Text>
        </div>

        <Form
          name="login"
          size="large"
          onFinish={onFinish}
          autoComplete="off"
          initialValues={{ username: '', password: '' }}
        >
          <Form.Item
            name="username"
            rules={[{ required: true, message: '请输入用户名' }]}
          >
            <Input
              prefix={<UserOutlined style={{ color: '#bfbfbf' }} />}
              placeholder="用户名"
              autoFocus
            />
          </Form.Item>

          <Form.Item
            name="password"
            rules={[{ required: true, message: '请输入密码' }]}
          >
            <Input.Password
              prefix={<LockOutlined style={{ color: '#bfbfbf' }} />}
              placeholder="密码"
            />
          </Form.Item>

          <Form.Item style={{ marginBottom: 12 }}>
            <Button
              type="primary"
              htmlType="submit"
              loading={loading}
              block
              style={{ height: 44, fontSize: 15 }}
            >
              登 录
            </Button>
          </Form.Item>
        </Form>

        <div className="login-footer">
          <Text style={{ fontSize: 12, color: '#bbb' }}>
            还没有账号？{' '}
            <a onClick={() => navigate('/register')}>
              立即注册
            </a>
          </Text>
        </div>
      </Card>
    </div>
  );
}
